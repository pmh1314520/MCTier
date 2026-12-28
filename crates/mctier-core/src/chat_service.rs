/**
 * P2P chat service.
 *
 * The HTTP service is deliberately scoped to the current EasyTier interface.
 * Authentication has two independent layers:
 *
 * 1. The signaling-issued per-lobby token gates the endpoint at all. Every
 *    member of the lobby knows it, so on its own it only proves membership.
 * 2. Cross-peer requests must additionally carry a per-member signature (see
 *    [`super::chat_auth`]). The signer is resolved by key id and verified
 *    against the public key that signaling published for that player, so
 *    attribution no longer depends on the TCP source address.
 *
 * The source IP is still cross-checked, but only as a consistency hint: a
 * member that spoofs another member's virtual IP cannot produce a signature for
 * that member's key, so the request is refused. Request fields such as
 * player_id/player_name are never used for authorization or attribution.
 */
use std::collections::{HashMap, HashSet, VecDeque};
use std::net::{IpAddr, Ipv4Addr, SocketAddr};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use axum::{
    body::Bytes,
    extract::{ConnectInfo, DefaultBodyLimit, Path as AxumPath, Query, State},
    http::{header, HeaderMap, StatusCode},
    response::sse::{Event, KeepAlive, Sse},
    routing::{get, post},
    Json, Router,
};
use futures_util::stream::Stream;
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use tokio::sync::{broadcast, Mutex};
use tokio_stream::wrappers::BroadcastStream;
use tokio_stream::StreamExt;

use super::chat_auth::{
    canonical_request, is_fresh_timestamp, is_valid_key_id, is_valid_nonce, key_id_for_public_key,
    parse_public_key_b64, parse_timestamp, verify_signature, ChatSigner, ReplayGuard,
    CHAT_KEY_ID_HEADER, CHAT_NONCE_HEADER, CHAT_SIGNATURE_HEADER, CHAT_TIMESTAMP_HEADER,
};
use super::http_cors::lan_cors_layer;

pub const CHAT_SERVER_PORT: u16 = 14540;
pub const CHAT_TOKEN_HEX_BYTES: usize = 64;
pub const MAX_HISTORY_MESSAGES: usize = 1000;
pub const MAX_HISTORY_BYTES: usize = 12 * 1024 * 1024;
pub const MAX_HTTP_BODY_BYTES: usize = 12 * 1024 * 1024;
pub const MAX_TEXT_BYTES: usize = 16 * 1024;
pub const MAX_IMAGE_BYTES: usize = 2 * 1024 * 1024;
pub const MAX_IMAGE_CONTENT_BYTES: usize = 256;
pub const MAX_FILE_CONTENT_BYTES: usize = 1024;
pub const MAX_CHAT_ATTACHMENT_BYTES: u64 = 64 * 1024 * 1024;
pub const MAX_ANNOUNCE_BYTES: usize = 16 * 1024;
pub const MAX_VOICE_GROUP_BYTES: usize = 32;
pub const MAX_CLIPBOARD_BYTES: usize = 16 * 1024;
pub const MAX_TODO_BYTES: usize = 64 * 1024;
pub const MAX_WHITEBOARD_BYTES: usize = 64 * 1024;
pub const MAX_RECALL_BYTES: usize = 128;
pub const MAX_AVATAR_BYTES: usize = 192 * 1024;
pub const MAX_ID_BYTES: usize = 128;
pub const MAX_PLAYER_NAME_BYTES: usize = 256;
pub const MAX_CHAT_PEERS: usize = 64;
pub const RECALL_WINDOW_SECS: u64 = 2 * 60;
pub const CHAT_TOKEN_HEADER: &str = "x-mctier-chat-token";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ChatMessage {
    pub id: String,
    pub player_id: String,
    pub player_name: String,
    pub content: String,
    pub message_type: MessageType,
    pub timestamp: u64,
    pub image_data: Option<Vec<u8>>,
    #[serde(default)]
    pub recipient_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ChatAttachmentMeta {
    pub id: String,
    pub name: String,
    pub mime: String,
    pub size: u64,
}

#[derive(Debug, Clone)]
struct LocalChatAttachment {
    meta: ChatAttachmentMeta,
    path: PathBuf,
    recipient_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "lowercase")]
pub enum MessageType {
    Text,
    Image,
    Voice,
    File,
    Announce,
    VoiceGroup,
    Clipboard,
    Todo,
    Whiteboard,
    Recall,
    Avatar,
}

#[derive(Debug, Deserialize)]
pub struct GetMessagesQuery {
    pub since: Option<u64>,
}

/// Authoritative identity received from the authenticated signaling snapshot.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ChatPeerIdentity {
    pub player_id: String,
    pub player_name: String,
    pub virtual_ip: String,
    /// Base64 X.509 SubjectPublicKeyInfo DER of this member's chat signing key,
    /// as published by signaling. `None` means the peer did not present one
    /// (an older client); such a peer cannot pass signature verification.
    #[serde(default)]
    pub chat_public_key: Option<String>,
}

/// Player fields are retained for wire compatibility but are ignored by the
/// receiver in favor of the TCP source IP identity map.
#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct SendMessageRequest {
    #[serde(default)]
    pub id: Option<String>,
    pub player_id: String,
    pub player_name: String,
    pub content: String,
    pub message_type: MessageType,
    pub image_data: Option<Vec<u8>>,
    #[serde(default)]
    pub recipient_id: Option<String>,
}

#[derive(Debug, Clone)]
struct RateLimitKey {
    player_id: String,
    ip: IpAddr,
}

impl PartialEq for RateLimitKey {
    fn eq(&self, other: &Self) -> bool {
        self.player_id == other.player_id && self.ip == other.ip
    }
}

impl Eq for RateLimitKey {}

impl std::hash::Hash for RateLimitKey {
    fn hash<H: std::hash::Hasher>(&self, state: &mut H) {
        self.player_id.hash(state);
        self.ip.hash(state);
    }
}

#[derive(Clone)]
struct AppState {
    signer: Arc<RwLock<Option<Arc<ChatSigner>>>>,
    local_messages: Arc<RwLock<VecDeque<ChatMessage>>>,
    history_bytes: Arc<RwLock<usize>>,
    message_tx: broadcast::Sender<ChatMessage>,
    session: Arc<RwLock<Option<ChatSession>>>,
    rate_limiter: Arc<Mutex<HashMap<RateLimitKey, VecDeque<Instant>>>>,
    replay_guard: Arc<Mutex<ReplayGuard>>,
    attachments: Arc<RwLock<HashMap<String, LocalChatAttachment>>>,
}

/// A roster entry resolved by signing key id.
#[derive(Debug, Clone)]
struct VerifiedPeer {
    identity: ChatPeerIdentity,
    public_key_der: Vec<u8>,
}

#[derive(Debug, Clone)]
struct ChatSession {
    token: String,
    epoch: u64,
    identities: HashMap<IpAddr, ChatPeerIdentity>,
    /// Key id -> roster entry. This is the authoritative attribution path;
    /// `identities` is only used for the source-IP consistency check.
    peers_by_key: HashMap<String, VerifiedPeer>,
    local_identity: ChatPeerIdentity,
    host_id: Option<String>,
}

pub struct ChatService {
    local_messages: Arc<RwLock<VecDeque<ChatMessage>>>,
    history_bytes: Arc<RwLock<usize>>,
    virtual_ip: Arc<RwLock<Option<String>>>,
    server_handle: Arc<RwLock<Option<tokio::task::JoinHandle<()>>>>,
    message_tx: broadcast::Sender<ChatMessage>,
    session: Arc<RwLock<Option<ChatSession>>>,
    rate_limiter: Arc<Mutex<HashMap<RateLimitKey, VecDeque<Instant>>>>,
    replay_guard: Arc<Mutex<ReplayGuard>>,
    /// Protected installation identity loaded for the current lobby. Clearing
    /// a session disables signing; tokens and replay state still rotate.
    signer: Arc<RwLock<Option<Arc<ChatSigner>>>>,
    attachments: Arc<RwLock<HashMap<String, LocalChatAttachment>>>,
}

impl ChatService {
    pub fn encrypt_for_peer(
        &self,
        peer: &ChatPeerIdentity,
        path: &str,
        body: &[u8],
    ) -> Result<Vec<u8>, String> {
        let signer = self
            .signer
            .read()
            .clone()
            .ok_or("Chat identity unavailable")?;
        let token = self.get_chat_token().ok_or("Chat session unavailable")?;
        signer.encrypt(
            peer.chat_public_key
                .as_deref()
                .ok_or("Peer encryption identity unavailable")?,
            &token,
            path,
            body,
        )
    }

    pub fn decrypt_from_peer(
        &self,
        peer: &ChatPeerIdentity,
        path: &str,
        body: &[u8],
    ) -> Result<Vec<u8>, String> {
        let signer = self
            .signer
            .read()
            .clone()
            .ok_or("Chat identity unavailable")?;
        let token = self.get_chat_token().ok_or("Chat session unavailable")?;
        signer.decrypt(
            peer.chat_public_key
                .as_deref()
                .ok_or("Peer encryption identity unavailable")?,
            &token,
            path,
            body,
        )
    }
    pub fn new() -> Self {
        let (message_tx, _rx) = broadcast::channel(256);
        Self {
            local_messages: Arc::new(RwLock::new(VecDeque::new())),
            history_bytes: Arc::new(RwLock::new(0)),
            virtual_ip: Arc::new(RwLock::new(None)),
            server_handle: Arc::new(RwLock::new(None)),
            message_tx,
            session: Arc::new(RwLock::new(None)),
            rate_limiter: Arc::new(Mutex::new(HashMap::new())),
            replay_guard: Arc::new(Mutex::new(ReplayGuard::new())),
            signer: Arc::new(RwLock::new(None)),
            attachments: Arc::new(RwLock::new(HashMap::new())),
        }
    }

    /// Public key the renderer must hand to signaling before registering.
    ///
    /// The key pair is created on first use and then reused until the session
    /// is cleared, so the value published to signaling and the value used to
    /// sign requests cannot drift apart.
    pub fn ensure_signing_key(&self) -> Result<String, String> {
        if let Some(signer) = self.signer.read().as_ref() {
            return Ok(signer.public_key_b64());
        }
        let mut slot = self.signer.write();
        // Re-check under the write lock: two callers may race here.
        if let Some(signer) = slot.as_ref() {
            return Ok(signer.public_key_b64());
        }
        let signer = Arc::new(ChatSigner::local_identity()?);
        let encoded = signer.public_key_b64();
        *slot = Some(signer);
        Ok(encoded)
    }

    pub fn signing_public_key(&self) -> Option<String> {
        self.signer
            .read()
            .as_ref()
            .map(|signer| signer.public_key_b64())
    }

    pub fn signaling_identity(&self) -> Result<(String, String), String> {
        self.ensure_signing_key()?;
        let signer = self
            .signer()
            .ok_or_else(|| "信令签名身份未就绪".to_string())?;
        Ok((signer.identity_id(), signer.public_key_b64()))
    }

    pub fn sign_signaling_registration(
        &self,
        challenge: &str,
        lobby_name: &str,
        virtual_ip: &str,
    ) -> Result<(String, String, String), String> {
        let (client_id, identity_public_key) = self.signaling_identity()?;
        let signer = self
            .signer()
            .ok_or_else(|| "信令签名身份未就绪".to_string())?;
        let signature = signer.sign_signaling_registration(challenge, lobby_name, virtual_ip);
        Ok((client_id, identity_public_key, signature))
    }

    fn signer(&self) -> Option<Arc<ChatSigner>> {
        self.signer.read().clone()
    }

    /// Sign an outgoing request for the current session.
    ///
    /// `audience` is the recipient peer's virtual IP; binding it stops one
    /// member from relaying a request it received to a third member. Returns
    /// `None` when no session or no key is active, in which case the caller
    /// must not send at all.
    pub fn sign_request(
        &self,
        method: &str,
        path: &str,
        audience: &str,
        body: &[u8],
    ) -> Option<super::chat_auth::SignedRequestHeaders> {
        let signer = self.signer()?;
        let session = self.session.read();
        let session = session.as_ref()?;
        Some(signer.sign(
            method,
            path,
            audience,
            session.epoch,
            unix_seconds(),
            body,
            &session.token,
        ))
    }

    pub fn set_virtual_ip(&self, ip: String) {
        *self.virtual_ip.write() = Some(ip);
    }

    pub fn get_virtual_ip(&self) -> Option<String> {
        self.virtual_ip.read().clone()
    }

    pub fn get_chat_token(&self) -> Option<String> {
        self.session
            .read()
            .as_ref()
            .map(|session| session.token.clone())
    }

    pub fn get_local_identity(&self) -> Option<ChatPeerIdentity> {
        self.session
            .read()
            .as_ref()
            .map(|session| session.local_identity.clone())
    }

    pub fn set_session(
        &self,
        token: String,
        epoch: u64,
        player_id: String,
        player_name: String,
        host_id: Option<String>,
        peers: Vec<ChatPeerIdentity>,
    ) -> Result<(), String> {
        if !is_valid_chat_token(&token) {
            return Err("聊天令牌格式无效".to_string());
        }
        if epoch == 0 {
            return Err("聊天令牌 epoch 无效".to_string());
        }
        let virtual_ip = self
            .get_virtual_ip()
            .ok_or_else(|| "虚拟IP未设置".to_string())?;
        // The local signing key must exist before a session opens, otherwise
        // this peer could neither sign its own sends nor be verified by others.
        let local_public_key = self
            .signing_public_key()
            .ok_or_else(|| "聊天签名密钥尚未生成".to_string())?;
        let local = ChatPeerIdentity {
            player_id,
            player_name,
            virtual_ip,
            chat_public_key: Some(local_public_key),
        };
        let map = build_identity_map(&local, peers)?;
        validate_host_id(host_id.as_deref(), &map)?;
        let peers_by_key = build_key_map(&map)?;

        let mut session = self.session.write();
        if let Some(current) = session.as_ref() {
            if current.local_identity != local {
                return Err("聊天会话身份发生变化，必须先停止旧会话".to_string());
            }
            if epoch < current.epoch {
                return Err("拒绝过期的聊天令牌 epoch".to_string());
            }
            if epoch == current.epoch && token != current.token {
                return Err("同一聊天 epoch 收到不一致令牌".to_string());
            }
        }
        *session = Some(ChatSession {
            token,
            epoch,
            identities: map,
            peers_by_key,
            local_identity: local,
            host_id,
        });
        Ok(())
    }

    pub fn update_peer_identities(
        &self,
        peers: Vec<ChatPeerIdentity>,
        host_id: Option<String>,
    ) -> Result<(), String> {
        let mut session = self.session.write();
        let current = session
            .as_mut()
            .ok_or_else(|| "聊天会话尚未初始化".to_string())?;
        let local = current.local_identity.clone();
        let map = build_identity_map(&local, peers)?;
        validate_host_id(host_id.as_deref(), &map)?;
        let peers_by_key = build_key_map(&map)?;
        current.host_id = host_id;
        current.identities = map;
        current.peers_by_key = peers_by_key;
        Ok(())
    }

    pub fn allowed_peer_ips(&self, requested: &[String]) -> Vec<String> {
        let session = self.session.read();
        let Some(session) = session.as_ref() else {
            return Vec::new();
        };
        requested
            .iter()
            .filter_map(|raw| {
                let ip = raw.parse::<IpAddr>().ok()?;
                let identity = session.identities.get(&ip)?;
                if session.local_identity.player_id == identity.player_id {
                    return None;
                }
                Some(ip.to_string())
            })
            .collect()
    }

    pub fn authoritative_peers(&self) -> Vec<ChatPeerIdentity> {
        let session = self.session.read();
        let Some(session) = session.as_ref() else {
            return Vec::new();
        };
        let mut peers = session
            .identities
            .values()
            .filter(|identity| identity.player_id != session.local_identity.player_id)
            .cloned()
            .collect::<Vec<_>>();
        peers.sort_by(|left, right| left.player_id.cmp(&right.player_id));
        peers
    }

    pub fn local_is_host(&self) -> bool {
        self.session.read().as_ref().is_some_and(|session| {
            session.host_id.as_deref() == Some(session.local_identity.player_id.as_str())
        })
    }

    pub fn get_host_id(&self) -> Option<String> {
        self.session
            .read()
            .as_ref()
            .and_then(|session| session.host_id.clone())
    }

    /// Clearing a session removes its authorization and in-memory signer.
    /// Rejoining reloads the protected identity but requires fresh registration.
    pub fn clear_session(&self) {
        *self.session.write() = None;
        *self.signer.write() = None;
    }

    /// Revoke the current signaling-issued authorization without rotating the
    /// device signer or stopping the bound HTTP service. A newly authenticated
    /// WebSocket registration can then install a fresh epoch baseline even when
    /// an in-memory signaling server restarted its counter.
    pub async fn reset_auth_baseline(&self) {
        *self.session.write() = None;
        self.rate_limiter.lock().await.clear();
        self.replay_guard.lock().await.clear();
    }

    /// Start only after a signaling-issued token has configured this session.
    pub async fn start_server(&self) -> Result<(), Box<dyn std::error::Error>> {
        if self.is_running() {
            // A task can finish after an OS/network reset while its handle is
            // still present. Abort and recreate the listener instead of
            // leaving the UI with a false "running" state.
            // Take the handle in its own scope. Keeping the write guard alive
            // through the `if let` body would deadlock when putting a live
            // handle back into the same RwLock.
            let existing_handle = { self.server_handle.write().take() };
            if let Some(handle) = existing_handle {
                if !handle.is_finished() {
                    *self.server_handle.write() = Some(handle);
                    return Ok(());
                }
            }
        }
        let session = self
            .session
            .read()
            .clone()
            .ok_or_else(|| "聊天会话未就绪".to_string())?;
        if !is_valid_chat_token(&session.token) {
            return Err("聊天令牌格式无效".into());
        }
        let virtual_ip = self
            .get_virtual_ip()
            .ok_or_else(|| "虚拟IP未设置".to_string())?;
        let ip = parse_chat_ipv4(&virtual_ip)
            .ok_or_else(|| "聊天服务只能绑定可用的 EasyTier 虚拟 IPv4".to_string())?;
        if session.local_identity.virtual_ip != ip.to_string() {
            return Err("聊天会话身份与绑定虚拟 IP 不一致".into());
        }

        let app = Router::new()
            .route("/api/chat/messages", get(get_messages))
            .route("/api/chat/send", post(send_message))
            .route("/api/chat/stream", get(stream_messages))
            .route("/api/chat/attachment/:id", get(get_attachment))
            .layer(DefaultBodyLimit::max(MAX_HTTP_BODY_BYTES))
            .layer(lan_cors_layer())
            .with_state(AppState {
                signer: Arc::clone(&self.signer),
                local_messages: Arc::clone(&self.local_messages),
                history_bytes: Arc::clone(&self.history_bytes),
                message_tx: self.message_tx.clone(),
                session: Arc::clone(&self.session),
                rate_limiter: Arc::clone(&self.rate_limiter),
                replay_guard: Arc::clone(&self.replay_guard),
                attachments: Arc::clone(&self.attachments),
            });
        let address = SocketAddr::new(IpAddr::V4(ip), CHAT_SERVER_PORT);
        // EasyTier reports its assigned IP before Windows finishes creating
        // the TUN interface. Keep registration alive while that IP becomes bindable.
        let listener = retry_chat_bind(
            || std::future::ready(super::virtual_network::bind_service_listener(address)),
            Duration::from_secs(5),
        )
        .await
        .map_err(|error| {
            log::error!("聊天服务绑定失败: address={}, error={}", address, error);
            error
        })?;
        let server_task = tokio::spawn(async move {
            if let Err(error) = axum::serve(
                listener,
                app.into_make_service_with_connect_info::<SocketAddr>(),
            )
            .await
            {
                log::error!("聊天服务器运行错误: {}", error);
            }
        });
        *self.server_handle.write() = Some(server_task);
        Ok(())
    }

    /// Reset state for a lobby that has already reserved this signer as its
    /// signaling identity. Unlike `stop_server`, this must not rotate the key
    /// between the native lobby command and the renderer's registration.
    pub async fn reset_for_lobby(&self) {
        if let Some(handle) = self.server_handle.write().take() {
            handle.abort();
        }
        *self.session.write() = None;
        self.clear_local_messages();
        self.clear_local_attachments();
        self.rate_limiter.lock().await.clear();
        self.replay_guard.lock().await.clear();
        *self.virtual_ip.write() = None;
    }

    pub async fn stop_server(&self) {
        self.reset_for_lobby().await;
        *self.signer.write() = None;
    }

    pub fn is_running(&self) -> bool {
        self.server_handle.read().is_some()
    }

    pub fn add_local_message(&self, message: ChatMessage) -> bool {
        store_message(
            &self.local_messages,
            &self.history_bytes,
            &self.message_tx,
            message,
        )
    }

    pub fn get_local_messages(&self, since: Option<u64>) -> Vec<ChatMessage> {
        let messages = self.local_messages.read();
        messages
            .iter()
            .filter(|message| since.is_none_or(|timestamp| message.timestamp > timestamp))
            .cloned()
            .collect()
    }

    pub fn clear_local_messages(&self) {
        self.local_messages.write().clear();
        *self.history_bytes.write() = 0;
    }

    pub fn register_attachment(
        &self,
        meta: ChatAttachmentMeta,
        path: PathBuf,
        recipient_id: Option<String>,
    ) -> Result<(), String> {
        if !valid_attachment_meta(&meta) {
            return Err("聊天附件元数据无效".to_string());
        }
        let metadata = std::fs::symlink_metadata(&path)
            .map_err(|error| format!("读取聊天附件失败: {error}"))?;
        if !metadata.is_file() || metadata.file_type().is_symlink() || metadata.len() != meta.size {
            return Err("聊天附件不是可用的普通文件".to_string());
        }
        self.attachments.write().insert(
            meta.id.clone(),
            LocalChatAttachment {
                meta,
                path,
                recipient_id,
            },
        );
        Ok(())
    }

    pub fn has_attachment(&self, id: &str, recipient_id: Option<&str>) -> bool {
        self.attachments
            .read()
            .get(id)
            .is_some_and(|attachment| attachment.recipient_id.as_deref() == recipient_id)
    }

    pub fn peer_by_player_id(&self, player_id: &str) -> Option<ChatPeerIdentity> {
        self.session
            .read()
            .as_ref()?
            .identities
            .values()
            .find(|identity| identity.player_id == player_id)
            .cloned()
    }

    pub fn local_attachment_path(&self, meta: &ChatAttachmentMeta) -> Option<PathBuf> {
        self.attachments
            .read()
            .get(&meta.id)
            .and_then(|attachment| (attachment.meta == *meta).then(|| attachment.path.clone()))
    }

    fn clear_local_attachments(&self) {
        let attachments = std::mem::take(&mut *self.attachments.write());
        for attachment in attachments.into_values() {
            let _ = std::fs::remove_file(attachment.path);
        }
    }
}

async fn retry_chat_bind<T, F, Fut>(mut bind: F, timeout: Duration) -> std::io::Result<T>
where
    F: FnMut() -> Fut,
    Fut: std::future::Future<Output = std::io::Result<T>>,
{
    let deadline = tokio::time::Instant::now() + timeout;
    loop {
        match bind().await {
            Ok(listener) => return Ok(listener),
            Err(error) => {
                if !matches!(
                    error.kind(),
                    std::io::ErrorKind::AddrInUse | std::io::ErrorKind::AddrNotAvailable
                ) || tokio::time::Instant::now() >= deadline
                {
                    return Err(error);
                }
                tokio::time::sleep_until(
                    deadline.min(tokio::time::Instant::now() + Duration::from_millis(100)),
                )
                .await;
            }
        }
    }
}

fn build_identity_map(
    local: &ChatPeerIdentity,
    peers: Vec<ChatPeerIdentity>,
) -> Result<HashMap<IpAddr, ChatPeerIdentity>, String> {
    if peers.len() > MAX_CHAT_PEERS {
        return Err("大厅聊天成员数量超过限制".to_string());
    }
    let mut map = HashMap::new();
    let mut player_ids = HashSet::new();
    for identity in std::iter::once(local.clone()).chain(peers) {
        if identity.player_id.is_empty()
            || identity.player_id.len() > MAX_ID_BYTES
            || identity.player_id.chars().any(char::is_control)
            || identity.player_name.is_empty()
            || identity.player_name.len() > MAX_PLAYER_NAME_BYTES
            || identity.player_name.chars().any(char::is_control)
        {
            return Err("大厅成员身份字段超出限制".to_string());
        }
        if !player_ids.insert(identity.player_id.clone()) {
            return Err("大厅成员玩家ID重复".to_string());
        }
        let ip = parse_chat_ipv4(&identity.virtual_ip)
            .ok_or_else(|| "大厅成员必须使用可用的 EasyTier 虚拟 IPv4".to_string())?;
        let normalized = ChatPeerIdentity {
            virtual_ip: ip.to_string(),
            ..identity
        };
        if map.insert(IpAddr::V4(ip), normalized).is_some() {
            return Err("大厅成员虚拟IP重复".to_string());
        }
    }
    Ok(map)
}

/// Index the roster by signing key id.
///
/// A duplicate key id is refused outright: two members presenting the same
/// public key would make attribution ambiguous, which is exactly the property
/// this mechanism exists to guarantee. Members without a published key are
/// simply absent from the map, so their requests cannot be verified.
fn build_key_map(
    identities: &HashMap<IpAddr, ChatPeerIdentity>,
) -> Result<HashMap<String, VerifiedPeer>, String> {
    let mut by_key = HashMap::new();
    for identity in identities.values() {
        let Some(encoded) = identity.chat_public_key.as_deref() else {
            continue;
        };
        let public_key_der = parse_public_key_b64(encoded)
            .ok_or_else(|| "大厅成员的聊天签名公钥无效".to_string())?;
        let key_id = key_id_for_public_key(&public_key_der);
        let entry = VerifiedPeer {
            identity: identity.clone(),
            public_key_der,
        };
        if by_key.insert(key_id, entry).is_some() {
            return Err("大厅成员聊天签名公钥重复".to_string());
        }
    }
    Ok(by_key)
}

fn parse_chat_ipv4(raw: &str) -> Option<Ipv4Addr> {
    let ip = raw.trim().parse::<Ipv4Addr>().ok()?;
    let octets = ip.octets();
    if octets[..3] != [10, 126, 126] || octets[3] == 0 || octets[3] == 255 {
        return None;
    }
    Some(ip)
}

fn validate_host_id(
    host_id: Option<&str>,
    identities: &HashMap<IpAddr, ChatPeerIdentity>,
) -> Result<(), String> {
    if host_id.is_some_and(|host| {
        !identities
            .values()
            .any(|identity| identity.player_id == host)
    }) {
        return Err("房主身份不在当前大厅成员列表中".to_string());
    }
    Ok(())
}

fn is_valid_chat_token(token: &str) -> bool {
    token.len() == CHAT_TOKEN_HEX_BYTES
        && token.as_bytes().iter().all(|byte| byte.is_ascii_hexdigit())
}

pub fn is_message_id_for_player(id: &str, player_id: &str) -> bool {
    !id.is_empty()
        && id.len() <= MAX_ID_BYTES
        && !id.chars().any(char::is_control)
        && [format!("msg-{player_id}-"), format!("recall-{player_id}-")]
            .iter()
            .any(|prefix| id.starts_with(prefix) && id.len() > prefix.len())
}

fn constant_time_eq(left: &[u8], right: &[u8]) -> bool {
    let mut difference = (left.len() ^ right.len()) as u8;
    let max_len = left.len().max(right.len());
    for index in 0..max_len {
        let lhs = left.get(index).copied().unwrap_or(0);
        let rhs = right.get(index).copied().unwrap_or(0);
        difference |= lhs ^ rhs;
    }
    difference == 0
}

/// Outcome of a fully authenticated request.
struct SignedAuth {
    identity: ChatPeerIdentity,
    key_id: String,
    nonce: String,
    timestamp: u64,
}

/// Membership gate: the shared per-lobby token.
///
/// This proves the caller is in the lobby but says nothing about *which*
/// member it is, because every member holds the same value.
fn authenticated_session_token(headers: &HeaderMap, state: &AppState) -> Result<(), StatusCode> {
    let supplied = headers
        .get(CHAT_TOKEN_HEADER)
        .and_then(|value| value.to_str().ok())
        .unwrap_or("");
    let session = state.session.read();
    let session = session.as_ref().ok_or(StatusCode::UNAUTHORIZED)?;
    if !constant_time_eq(supplied.as_bytes(), session.token.as_bytes()) {
        return Err(StatusCode::UNAUTHORIZED);
    }
    Ok(())
}

/// Resolve and verify the caller's identity from its request signature.
///
/// The order matters: the token is checked first so unauthenticated probes
/// never reach the verifier, then the signer is resolved *by key id* and the
/// signature is verified against the roster-published public key. Only after
/// that is the source address examined, and then merely to confirm it matches
/// the address signaling recorded for that member.
///
/// Consequence: forging a virtual IP is useless. The attacker would still have
/// to produce a signature under the victim's key, and lacking the private key
/// it cannot. Conversely a member signing with its own key but arriving from
/// someone else's address is refused as inconsistent.
///
/// Replay protection is applied by the caller, which owns the async lock.
fn authenticate_signed_request(
    headers: &HeaderMap,
    peer: SocketAddr,
    state: &AppState,
    method: &str,
    path: &str,
    body: &[u8],
) -> Result<SignedAuth, StatusCode> {
    authenticated_session_token(headers, state)?;

    let header_value = |name: &str| -> Result<&str, StatusCode> {
        let mut values = headers.get_all(name).iter();
        let first = values.next().ok_or(StatusCode::UNAUTHORIZED)?;
        // A duplicated header is ambiguous; refuse rather than pick one.
        if values.next().is_some() {
            return Err(StatusCode::BAD_REQUEST);
        }
        first.to_str().map_err(|_| StatusCode::BAD_REQUEST)
    };

    let key_id = header_value(CHAT_KEY_ID_HEADER)?.trim().to_string();
    let signature = header_value(CHAT_SIGNATURE_HEADER)?.trim().to_string();
    let nonce = header_value(CHAT_NONCE_HEADER)?.trim().to_string();
    let timestamp =
        parse_timestamp(header_value(CHAT_TIMESTAMP_HEADER)?).ok_or(StatusCode::BAD_REQUEST)?;
    if !is_valid_key_id(&key_id) || !is_valid_nonce(&nonce) {
        return Err(StatusCode::BAD_REQUEST);
    }
    if !is_fresh_timestamp(timestamp, unix_seconds()) {
        return Err(StatusCode::UNAUTHORIZED);
    }

    let session = state.session.read();
    let session = session.as_ref().ok_or(StatusCode::UNAUTHORIZED)?;
    // Unknown key id means the member is not in the authoritative roster, or
    // published no key at all. Either way it cannot be attributed.
    let peer_entry = session
        .peers_by_key
        .get(&key_id)
        .ok_or(StatusCode::FORBIDDEN)?;

    // We are the audience: the signature must have been produced for this
    // member specifically, not for some other peer in the lobby.
    let canonical = canonical_request(
        method,
        path,
        &session.local_identity.virtual_ip,
        session.epoch,
        timestamp,
        &nonce,
        body,
        &session.token,
    );
    if !verify_signature(&peer_entry.public_key_der, &signature, &canonical) {
        return Err(StatusCode::UNAUTHORIZED);
    }

    // Source address is now only a consistency check against the roster.
    if peer_entry.identity.virtual_ip != peer.ip().to_string() {
        log::warn!(
            "拒绝签名与来源地址不一致的聊天请求: signer={}, 来源={}",
            peer_entry.identity.player_id,
            peer.ip()
        );
        return Err(StatusCode::FORBIDDEN);
    }

    Ok(SignedAuth {
        identity: peer_entry.identity.clone(),
        key_id,
        nonce,
        timestamp,
    })
}

/// Full authentication for one request, including replay rejection.
async fn authorize_request(
    headers: &HeaderMap,
    peer: SocketAddr,
    state: &AppState,
    method: &str,
    path: &str,
    body: &[u8],
) -> Result<ChatPeerIdentity, StatusCode> {
    let auth = authenticate_signed_request(headers, peer, state, method, path, body)?;
    let accepted = state.replay_guard.lock().await.accept(
        &auth.key_id,
        &auth.nonce,
        auth.timestamp,
        unix_seconds(),
    );
    if !accepted {
        log::warn!("拒绝重放的聊天请求: signer={}", auth.identity.player_id);
        return Err(StatusCode::UNAUTHORIZED);
    }
    if !allow_request(state, &auth.identity, peer.ip()).await {
        return Err(StatusCode::TOO_MANY_REQUESTS);
    }
    Ok(auth.identity)
}

fn require_json_body(headers: &HeaderMap, body: &Bytes) -> Result<(), StatusCode> {
    let mut content_lengths = headers.get_all(header::CONTENT_LENGTH).iter();
    let content_length = content_lengths
        .next()
        .and_then(|value| value.to_str().ok())
        .ok_or(StatusCode::LENGTH_REQUIRED)?;
    if content_lengths.next().is_some() {
        return Err(StatusCode::BAD_REQUEST);
    }
    let declared = content_length
        .parse::<usize>()
        .map_err(|_| StatusCode::BAD_REQUEST)?;
    if declared != body.len() {
        return Err(StatusCode::BAD_REQUEST);
    }
    if declared > MAX_HTTP_BODY_BYTES {
        return Err(StatusCode::PAYLOAD_TOO_LARGE);
    }
    let media_type = headers
        .get(header::CONTENT_TYPE)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.split(';').next())
        .map(str::trim)
        .unwrap_or("");
    if !media_type.eq_ignore_ascii_case("application/json") {
        return Err(StatusCode::UNSUPPORTED_MEDIA_TYPE);
    }
    Ok(())
}

async fn allow_request(state: &AppState, identity: &ChatPeerIdentity, ip: IpAddr) -> bool {
    let key = RateLimitKey {
        player_id: identity.player_id.clone(),
        ip,
    };
    let now = Instant::now();
    let mut limiter = state.rate_limiter.lock().await;
    let entries = limiter.entry(key).or_default();
    while entries
        .front()
        .is_some_and(|timestamp| now.duration_since(*timestamp) > Duration::from_secs(3))
    {
        entries.pop_front();
    }
    if entries.len() >= 12 {
        return false;
    }
    entries.push_back(now);
    if limiter.len() > 256 {
        limiter.retain(|_, entries| !entries.is_empty());
    }
    true
}

fn validate_request(
    request: &SendMessageRequest,
    identity: &ChatPeerIdentity,
    state: &AppState,
) -> Result<(), StatusCode> {
    if let Some(recipient) = request.recipient_id.as_deref() {
        let session = state.session.read();
        if session
            .as_ref()
            .map(|session| session.local_identity.player_id.as_str())
            != Some(recipient)
        {
            return Err(StatusCode::FORBIDDEN);
        }
    }
    if request
        .id
        .as_deref()
        .is_some_and(|id| !is_message_id_for_player(id, identity.player_id.as_str()))
    {
        return Err(StatusCode::BAD_REQUEST);
    }
    let content_bytes = request.content.as_bytes().len();
    match request.message_type {
        MessageType::Voice => {
            if !valid_voice_payload(&request.content, request.image_data.as_deref()) {
                return Err(StatusCode::BAD_REQUEST);
            }
        }
        MessageType::File => {
            if content_bytes == 0
                || content_bytes > MAX_FILE_CONTENT_BYTES
                || request.image_data.is_some()
            {
                return Err(StatusCode::BAD_REQUEST);
            }
            let meta = serde_json::from_str::<ChatAttachmentMeta>(&request.content)
                .map_err(|_| StatusCode::BAD_REQUEST)?;
            if !valid_attachment_meta(&meta) {
                return Err(StatusCode::BAD_REQUEST);
            }
        }
        MessageType::Text => {
            if content_bytes == 0 || content_bytes > MAX_TEXT_BYTES || request.image_data.is_some()
            {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
        MessageType::Image => {
            if content_bytes > MAX_IMAGE_CONTENT_BYTES {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
            let image = request.image_data.as_ref().ok_or(StatusCode::BAD_REQUEST)?;
            if image.is_empty() || image.len() > MAX_IMAGE_BYTES {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
        MessageType::Announce => {
            if content_bytes > MAX_ANNOUNCE_BYTES || request.image_data.is_some() {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
            if state
                .session
                .read()
                .as_ref()
                .and_then(|session| session.host_id.as_deref())
                != Some(identity.player_id.as_str())
            {
                return Err(StatusCode::FORBIDDEN);
            }
        }
        MessageType::VoiceGroup => {
            if content_bytes > MAX_VOICE_GROUP_BYTES || request.image_data.is_some() {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
            let group = request
                .content
                .parse::<u8>()
                .map_err(|_| StatusCode::BAD_REQUEST)?;
            if group > 4 {
                return Err(StatusCode::BAD_REQUEST);
            }
        }
        MessageType::Clipboard => {
            if content_bytes > MAX_CLIPBOARD_BYTES || request.image_data.is_some() {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
        MessageType::Todo => {
            if content_bytes > MAX_TODO_BYTES || request.image_data.is_some() {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
        MessageType::Whiteboard => {
            if content_bytes > MAX_WHITEBOARD_BYTES || request.image_data.is_some() {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
        MessageType::Recall => {
            if content_bytes == 0
                || content_bytes > MAX_RECALL_BYTES
                || request.image_data.is_some()
            {
                return Err(StatusCode::BAD_REQUEST);
            }
            let messages = state.local_messages.read();
            let target = messages
                .iter()
                .find(|message| message.id == request.content)
                .ok_or(StatusCode::FORBIDDEN)?;
            if target.player_id != identity.player_id
                || unix_seconds().saturating_sub(target.timestamp) > RECALL_WINDOW_SECS
            {
                return Err(StatusCode::FORBIDDEN);
            }
        }
        MessageType::Avatar => {
            if content_bytes > MAX_AVATAR_BYTES
                || request.image_data.is_some()
                || (!request.content.is_empty() && !request.content.starts_with("data:image/"))
            {
                return Err(StatusCode::PAYLOAD_TOO_LARGE);
            }
        }
    }
    Ok(())
}

fn unix_seconds() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .unwrap_or(0)
}

fn message_size(message: &ChatMessage) -> Option<usize> {
    serde_json::to_vec(message).ok().map(|bytes| bytes.len())
}

fn store_message(
    local_messages: &Arc<RwLock<VecDeque<ChatMessage>>>,
    history_bytes: &Arc<RwLock<usize>>,
    message_tx: &broadcast::Sender<ChatMessage>,
    message: ChatMessage,
) -> bool {
    let Some(size) = message_size(&message) else {
        return false;
    };
    if size > MAX_HISTORY_BYTES {
        return false;
    }
    let mut messages = local_messages.write();
    let mut bytes = history_bytes.write();
    if messages.iter().any(|stored| stored.id == message.id) {
        return false;
    }
    while messages.len() >= MAX_HISTORY_MESSAGES || *bytes + size > MAX_HISTORY_BYTES {
        if let Some(oldest) = messages.pop_front() {
            *bytes = bytes.saturating_sub(message_size(&oldest).unwrap_or(0));
        } else {
            break;
        }
    }
    *bytes += size;
    messages.push_back(message.clone());
    let _ = message_tx.send(message);
    true
}

async fn get_messages(
    ConnectInfo(peer): ConnectInfo<SocketAddr>,
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(params): Query<GetMessagesQuery>,
) -> Result<Json<serde_json::Value>, StatusCode> {
    // History reads are signed too: otherwise a member could spoof another
    // member's address and harvest the history attributed to them.
    let requester =
        authorize_request(&headers, peer, &state, "GET", "/api/chat/messages", &[]).await?;
    let messages = state.local_messages.read();
    let result: Vec<ChatMessage> = messages
        .iter()
        .filter(|message| {
            params
                .since
                .is_none_or(|timestamp| message.timestamp > timestamp)
                && (message.recipient_id.is_none()
                    || message.recipient_id.as_deref() == Some(requester.player_id.as_str())
                    || message.player_id == requester.player_id)
        })
        .cloned()
        .collect();
    let signer = state
        .signer
        .read()
        .clone()
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let token = state
        .session
        .read()
        .as_ref()
        .map(|s| s.token.clone())
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let body = serde_json::to_vec(&result).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    let encrypted = signer
        .encrypt(
            requester
                .chat_public_key
                .as_deref()
                .ok_or(StatusCode::UNAUTHORIZED)?,
            &token,
            "/api/chat/messages",
            &body,
        )
        .map_err(|_| StatusCode::UNAUTHORIZED)?;
    Ok(Json(
        serde_json::from_slice(&encrypted).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?,
    ))
}

pub fn valid_voice_payload(content: &str, data: Option<&[u8]>) -> bool {
    let Some(data) = data else {
        return false;
    };
    if data.is_empty() || data.len() > 2 * 1024 * 1024 || content.len() > 128 {
        return false;
    }
    let Ok(meta) = serde_json::from_str::<serde_json::Value>(content) else {
        return false;
    };
    let duration = meta["duration"].as_f64().unwrap_or(0.0);
    let mime = meta["mime"].as_str().unwrap_or("");
    (0.5..=60.5).contains(&duration)
        && match mime {
            "audio/webm" => data.starts_with(&[0x1a, 0x45, 0xdf, 0xa3]),
            "audio/ogg" => data.starts_with(b"OggS"),
            "audio/wav" => data.starts_with(b"RIFF") && data.get(8..12) == Some(b"WAVE"),
            "audio/mp4" => data.get(4..8) == Some(b"ftyp"),
            _ => false,
        }
}

pub fn valid_attachment_meta(meta: &ChatAttachmentMeta) -> bool {
    let valid_id = (12..=128).contains(&meta.id.len())
        && meta
            .id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-' || byte == b'_');
    let valid_name = !meta.name.is_empty()
        && meta.name.chars().count() <= 180
        && !meta
            .name
            .chars()
            .any(|ch| ch.is_control() || matches!(ch, '/' | '\\' | ':'))
        && meta.name != "."
        && meta.name != "..";
    let valid_mime = !meta.mime.is_empty()
        && meta.mime.len() <= 128
        && meta
            .mime
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'/' | b'+' | b'-' | b'.'));
    valid_id && valid_name && valid_mime && (1..=MAX_CHAT_ATTACHMENT_BYTES).contains(&meta.size)
}

async fn send_message(
    ConnectInfo(peer): ConnectInfo<SocketAddr>,
    State(state): State<AppState>,
    headers: HeaderMap,
    body: Bytes,
) -> Result<Json<serde_json::Value>, StatusCode> {
    // The signature covers the exact body bytes, so attribution and content
    // are bound together: neither can be swapped without invalidating it.
    let identity =
        authorize_request(&headers, peer, &state, "POST", "/api/chat/send", &body).await?;
    require_json_body(&headers, &body)?;
    let signer = state
        .signer
        .read()
        .clone()
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let token = state
        .session
        .read()
        .as_ref()
        .map(|s| s.token.clone())
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let body = signer
        .decrypt(
            identity
                .chat_public_key
                .as_deref()
                .ok_or(StatusCode::UNAUTHORIZED)?,
            &token,
            "/api/chat/send",
            &body,
        )
        .map_err(|_| StatusCode::BAD_REQUEST)?;
    let request =
        serde_json::from_slice::<SendMessageRequest>(&body).map_err(|_| StatusCode::BAD_REQUEST)?;
    validate_request(&request, &identity, &state)?;
    let message = ChatMessage {
        id: request
            .id
            .unwrap_or_else(|| format!("msg-{}-{}", identity.player_id, uuid::Uuid::new_v4())),
        player_id: identity.player_id,
        player_name: identity.player_name,
        content: request.content,
        message_type: request.message_type,
        timestamp: unix_seconds(),
        image_data: request.image_data,
        recipient_id: request.recipient_id,
    };
    if !store_message(
        &state.local_messages,
        &state.history_bytes,
        &state.message_tx,
        message.clone(),
    ) {
        return Err(StatusCode::PAYLOAD_TOO_LARGE);
    }
    Ok(Json(serde_json::json!({"accepted": true})))
}

async fn get_attachment(
    ConnectInfo(peer): ConnectInfo<SocketAddr>,
    State(state): State<AppState>,
    AxumPath(id): AxumPath<String>,
    headers: HeaderMap,
) -> Result<Bytes, StatusCode> {
    if id.len() > 128
        || !id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-' || byte == b'_')
    {
        return Err(StatusCode::BAD_REQUEST);
    }
    let path = format!("/api/chat/attachment/{id}");
    let requester = authorize_request(&headers, peer, &state, "GET", &path, &[]).await?;
    let attachment = state
        .attachments
        .read()
        .get(&id)
        .cloned()
        .ok_or(StatusCode::NOT_FOUND)?;
    if attachment
        .recipient_id
        .as_deref()
        .is_some_and(|recipient| recipient != requester.player_id)
    {
        return Err(StatusCode::FORBIDDEN);
    }
    let metadata = tokio::fs::metadata(&attachment.path)
        .await
        .map_err(|_| StatusCode::NOT_FOUND)?;
    if !metadata.is_file()
        || metadata.len() != attachment.meta.size
        || metadata.len() > MAX_CHAT_ATTACHMENT_BYTES
    {
        return Err(StatusCode::GONE);
    }
    let plain = tokio::fs::read(&attachment.path)
        .await
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    let signer = state
        .signer
        .read()
        .clone()
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let token = state
        .session
        .read()
        .as_ref()
        .map(|session| session.token.clone())
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let encrypted = signer
        .encrypt(
            requester
                .chat_public_key
                .as_deref()
                .ok_or(StatusCode::UNAUTHORIZED)?,
            &token,
            &path,
            &plain,
        )
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    Ok(Bytes::from(encrypted))
}

// Bridge the small gap between two authenticated *local* SSE subscriptions.
// Incoming timestamps are assigned here on receipt, not by the peer. Keep
// media and stateful commands on the normal bounded history recovery path.
fn recent_chat_texts(
    history: &VecDeque<ChatMessage>,
    local_id: &str,
    now: u64,
) -> Vec<ChatMessage> {
    history
        .iter()
        .filter(|m| {
            m.timestamp >= now.saturating_sub(5)
                && m.player_id != local_id
                && m.recipient_id.as_deref().is_none_or(|id| id == local_id)
                && matches!(m.message_type, MessageType::Text | MessageType::Recall)
        })
        .cloned()
        .collect()
}

async fn stream_messages(
    ConnectInfo(peer): ConnectInfo<SocketAddr>,
    State(state): State<AppState>,
    headers: HeaderMap,
) -> Result<Sse<impl Stream<Item = Result<Event, std::convert::Infallible>>>, StatusCode> {
    // This endpoint exists purely for the local WebView to receive its own
    // messages, and the renderer holds no private key, so it cannot sign.
    // Instead it is restricted to the loopback-equivalent case: the request
    // must arrive from this host's own virtual IP. Traffic addressed to our own
    // address never leaves the machine, so a remote peer - even one that has
    // hijacked the overlay route for some other member - cannot reach it.
    authenticated_session_token(&headers, &state)?;
    let identity = {
        let session = state.session.read();
        let session = session.as_ref().ok_or(StatusCode::UNAUTHORIZED)?;
        if session.local_identity.virtual_ip != peer.ip().to_string() {
            return Err(StatusCode::FORBIDDEN);
        }
        session.local_identity.clone()
    };
    if !allow_request(&state, &identity, peer.ip()).await {
        return Err(StatusCode::TOO_MANY_REQUESTS);
    }
    // Subscribe first so arrivals racing the snapshot cannot be missed. The
    // renderer deduplicates the overlap by message ID, including prior streams.
    let receiver = state.message_tx.subscribe();
    let recent = recent_chat_texts(
        &state.local_messages.read(),
        &identity.player_id,
        unix_seconds(),
    );
    let live = BroadcastStream::new(receiver).filter_map(Result::ok);
    let stream = tokio_stream::iter(recent).chain(live).filter_map(|message| {
        serde_json::to_string(&message)
            .ok()
            .map(|json| Ok(Event::default().data(json)))
    });
    Ok(Sse::new(stream).keep_alive(
        KeepAlive::new()
            .interval(Duration::from_secs(15))
            .text("keep-alive"),
    ))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn local_stream_recovers_only_recent_incoming_chat_in_order() {
        let room = ChatMessage {
            id: "lobby".into(),
            player_id: "other".into(),
            player_name: "Other".into(),
            content: "Hello".into(),
            message_type: MessageType::Text,
            timestamp: 95,
            image_data: None,
            recipient_id: None,
        };
        let direct = ChatMessage {
            id: "direct".into(),
            recipient_id: Some("me".into()),
            ..room.clone()
        };
        let history = VecDeque::from([
            ChatMessage { timestamp: 94, ..room.clone() },
            ChatMessage { player_id: "me".into(), ..room.clone() },
            ChatMessage { recipient_id: Some("elsewhere".into()), ..room.clone() },
            ChatMessage { message_type: MessageType::Clipboard, ..room.clone() },
            room,
            direct.clone(),
            ChatMessage { id: "recall".into(), message_type: MessageType::Recall, ..direct },
        ]);
        let recent = recent_chat_texts(&history, "me", 100);
        assert_eq!(
            recent.iter().map(|m| m.id.as_str()).collect::<Vec<_>>(),
            ["lobby", "direct", "recall"]
        );
    }

    #[tokio::test]
    async fn encrypted_http_send_and_history_keep_private_messages_confidential() {
        let local = ChatSigner::generate().unwrap();
        let remote = ChatSigner::generate().unwrap();
        let service = ChatService::new();
        *service.signer.write() = Some(Arc::new(local));
        let local_identity = ChatPeerIdentity {
            player_id: "local".into(),
            player_name: "Local".into(),
            virtual_ip: "10.126.126.1".into(),
            chat_public_key: service.signing_public_key(),
        };
        let remote_identity = ChatPeerIdentity {
            player_id: "remote".into(),
            player_name: "Remote".into(),
            virtual_ip: "10.126.126.2".into(),
            chat_public_key: Some(remote.public_key_b64()),
        };
        let token = "a".repeat(64);
        service.set_virtual_ip(local_identity.virtual_ip.clone());
        service
            .set_session(
                token.clone(),
                1,
                local_identity.player_id.clone(),
                local_identity.player_name.clone(),
                Some("local".into()),
                vec![remote_identity.clone()],
            )
            .unwrap();
        let state = AppState {
            signer: service.signer.clone(),
            local_messages: service.local_messages.clone(),
            history_bytes: service.history_bytes.clone(),
            message_tx: service.message_tx.clone(),
            session: service.session.clone(),
            rate_limiter: service.rate_limiter.clone(),
            replay_guard: service.replay_guard.clone(),
            attachments: service.attachments.clone(),
        };
        let plain = serde_json::to_vec(&SendMessageRequest {
            id: Some("msg-remote-1".into()),
            player_id: "remote".into(),
            player_name: "Remote".into(),
            content: "private hello".into(),
            message_type: MessageType::Text,
            image_data: None,
            recipient_id: Some("local".into()),
        })
        .unwrap();
        let body = remote
            .encrypt(
                local_identity.chat_public_key.as_deref().unwrap(),
                &token,
                "/api/chat/send",
                &plain,
            )
            .unwrap();
        let headers_for = |method: &str, path: &str, body: &[u8]| {
            let signed = remote.sign(
                method,
                path,
                "10.126.126.1",
                1,
                unix_seconds(),
                body,
                &token,
            );
            let mut headers = HeaderMap::new();
            headers.insert(CHAT_TOKEN_HEADER, token.parse().unwrap());
            headers.insert(CHAT_KEY_ID_HEADER, signed.key_id.parse().unwrap());
            headers.insert(CHAT_SIGNATURE_HEADER, signed.signature.parse().unwrap());
            headers.insert(CHAT_TIMESTAMP_HEADER, signed.timestamp.parse().unwrap());
            headers.insert(CHAT_NONCE_HEADER, signed.nonce.parse().unwrap());
            headers.insert(header::CONTENT_TYPE, "application/json".parse().unwrap());
            headers.insert(
                header::CONTENT_LENGTH,
                body.len().to_string().parse().unwrap(),
            );
            headers
        };
        let peer: SocketAddr = "10.126.126.2:12345".parse().unwrap();
        assert!(send_message(
            ConnectInfo(peer),
            State(state.clone()),
            headers_for("POST", "/api/chat/send", &plain),
            Bytes::from(plain)
        )
        .await
        .is_err());
        let result = send_message(
            ConnectInfo(peer),
            State(state.clone()),
            headers_for("POST", "/api/chat/send", &body),
            Bytes::from(body),
        )
        .await
        .unwrap();
        assert_eq!(result.0["accepted"], true);
        let history = get_messages(
            ConnectInfo(peer),
            State(state),
            headers_for("GET", "/api/chat/messages", &[]),
            Query(GetMessagesQuery { since: None }),
        )
        .await
        .unwrap();
        let ciphertext = serde_json::to_vec(&history.0).unwrap();
        assert!(!String::from_utf8_lossy(&ciphertext).contains("private hello"));
        let decoded = remote
            .decrypt(
                local_identity.chat_public_key.as_deref().unwrap(),
                &token,
                "/api/chat/messages",
                &ciphertext,
            )
            .unwrap();
        let messages: Vec<ChatMessage> = serde_json::from_slice(&decoded).unwrap();
        assert_eq!(messages[0].content, "private hello");
    }

    #[tokio::test]
    async fn chat_bind_waits_for_virtual_adapter_and_port_release() {
        let mut attempts = 0;
        let result = retry_chat_bind(
            || {
                attempts += 1;
                std::future::ready(match attempts {
                    1 => Err(std::io::Error::from(std::io::ErrorKind::AddrNotAvailable)),
                    2 => Err(std::io::Error::from(std::io::ErrorKind::AddrInUse)),
                    _ => Ok("bound"),
                })
            },
            Duration::from_secs(1),
        )
        .await
        .unwrap();
        assert_eq!(result, "bound");
        assert_eq!(attempts, 3);
    }

    #[tokio::test]
    async fn chat_bind_is_bounded_and_does_not_retry_permission_errors() {
        for kind in [
            std::io::ErrorKind::PermissionDenied,
            std::io::ErrorKind::AddrNotAvailable,
        ] {
            let mut attempts = 0;
            let result = retry_chat_bind(
                || {
                    attempts += 1;
                    std::future::ready(Err::<(), _>(std::io::Error::from(kind)))
                },
                Duration::from_millis(5),
            )
            .await;
            assert_eq!(result.unwrap_err().kind(), kind);
            if kind == std::io::ErrorKind::PermissionDenied {
                assert_eq!(attempts, 1);
            } else {
                assert!(attempts <= 2);
            }
        }
    }

    #[tokio::test]
    async fn failed_registration_can_revoke_auth_without_changing_identity() {
        let service = ChatService::new();
        let before = service.signaling_identity().unwrap();
        service.set_virtual_ip("10.126.126.1".to_string());
        service
            .set_session(
                "a".repeat(64),
                1,
                before.0.clone(),
                "Local".to_string(),
                Some(before.0.clone()),
                vec![],
            )
            .unwrap();
        service.reset_auth_baseline().await;
        assert!(service.session.read().is_none());
        assert_eq!(service.signaling_identity().unwrap(), before);
        assert_eq!(service.get_virtual_ip().as_deref(), Some("10.126.126.1"));
        service
            .set_session(
                "b".repeat(64),
                1,
                before.0.clone(),
                "Local".to_string(),
                Some(before.0.clone()),
                vec![],
            )
            .unwrap();
        service.stop_server().await;
        // stop_server 会丢弃内存中缓存的 signer，下次使用再重新取得，因此这里应看到
        // 一个**新的**身份。该断言依赖 mctier-core 的 `test-identity` feature
        // （由本 crate 的 [dev-dependencies] 开启）让 local_identity() 每次新生成；
        // 生产路径读系统钥匙串，拿到的是同一个持久身份。
        assert_ne!(service.signaling_identity().unwrap(), before);
        assert!(service.session.read().is_none());
    }

    fn identity(ip: &str, id: &str) -> ChatPeerIdentity {
        ChatPeerIdentity {
            player_id: id.to_string(),
            player_name: id.to_string(),
            virtual_ip: ip.to_string(),
            chat_public_key: None,
        }
    }

    /// Identity carrying a real, freshly generated signing key.
    fn keyed_identity(ip: &str, id: &str) -> (ChatPeerIdentity, ChatSigner) {
        let signer = ChatSigner::generate().expect("generate signer");
        let mut identity = identity(ip, id);
        identity.chat_public_key = Some(signer.public_key_b64());
        (identity, signer)
    }

    #[test]
    fn key_map_indexes_members_by_their_signing_key() {
        let (local, local_signer) = keyed_identity("10.126.126.1", "local");
        let (peer, peer_signer) = keyed_identity("10.126.126.2", "peer");
        let identities =
            build_identity_map(&local, vec![peer.clone()]).expect("identity map should build");
        let by_key = build_key_map(&identities).expect("key map should build");

        assert_eq!(by_key.len(), 2);
        let local_key = key_id_for_public_key(
            &parse_public_key_b64(&local_signer.public_key_b64()).expect("local key"),
        );
        let peer_key = key_id_for_public_key(
            &parse_public_key_b64(&peer_signer.public_key_b64()).expect("peer key"),
        );
        assert_eq!(by_key[&local_key].identity.player_id, "local");
        assert_eq!(by_key[&peer_key].identity.player_id, "peer");
        // Attribution comes from the key, so the mapped virtual IP is the one
        // signaling published rather than anything the sender asserted.
        assert_eq!(by_key[&peer_key].identity.virtual_ip, "10.126.126.2");
    }

    #[test]
    fn key_map_rejects_two_members_sharing_one_signing_key() {
        // Duplicate keys would make attribution ambiguous, defeating the whole
        // mechanism, so the roster is refused rather than silently collapsed.
        let (local, signer) = keyed_identity("10.126.126.1", "local");
        let mut impostor = identity("10.126.126.2", "impostor");
        impostor.chat_public_key = Some(signer.public_key_b64());
        let identities = build_identity_map(&local, vec![impostor]).expect("identity map");
        assert!(build_key_map(&identities).is_err());
    }

    #[test]
    fn key_map_rejects_malformed_public_keys_and_skips_absent_ones() {
        let (local, _) = keyed_identity("10.126.126.1", "local");

        let mut broken = identity("10.126.126.2", "broken");
        broken.chat_public_key = Some("not-a-key".to_string());
        let identities = build_identity_map(&local, vec![broken]).expect("identity map");
        assert!(build_key_map(&identities).is_err());

        // A peer with no published key is simply not verifiable: it is absent
        // from the map instead of being trusted on address alone.
        let identities =
            build_identity_map(&local, vec![identity("10.126.126.3", "legacy")]).expect("map");
        let by_key = build_key_map(&identities).expect("key map");
        assert_eq!(by_key.len(), 1);
        assert!(by_key
            .values()
            .all(|entry| entry.identity.player_id != "legacy"));
    }

    #[test]
    fn a_session_signs_with_the_key_it_published() {
        let service = ChatService::new();
        service.set_virtual_ip("10.126.126.1".to_string());
        let published = service.ensure_signing_key().expect("key generation");
        // Repeated calls must not rotate the key, or the value handed to
        // signaling would stop matching the value used to sign.
        assert_eq!(service.ensure_signing_key().expect("stable key"), published);

        let (peer, _) = keyed_identity("10.126.126.2", "peer");
        service
            .set_session(
                "a".repeat(CHAT_TOKEN_HEX_BYTES),
                1,
                "local".to_string(),
                "local".to_string(),
                None,
                vec![peer],
            )
            .expect("session should install");

        let body = br#"{"content":"hi"}"#;
        let signed = service
            .sign_request("POST", "/api/chat/send", "10.126.126.2", body)
            .expect("request should be signable");
        let der = parse_public_key_b64(&published).expect("published key must parse");
        assert_eq!(signed.key_id, key_id_for_public_key(&der));
        let canonical = canonical_request(
            "POST",
            "/api/chat/send",
            "10.126.126.2",
            1,
            signed.timestamp.parse().expect("numeric timestamp"),
            &signed.nonce,
            body,
            &"a".repeat(CHAT_TOKEN_HEX_BYTES),
        );
        assert!(verify_signature(&der, &signed.signature, &canonical));
        // The same signature must not satisfy a different recipient.
        let other_audience = canonical_request(
            "POST",
            "/api/chat/send",
            "10.126.126.3",
            1,
            signed.timestamp.parse().expect("numeric timestamp"),
            &signed.nonce,
            body,
            &"a".repeat(CHAT_TOKEN_HEX_BYTES),
        );
        assert!(!verify_signature(&der, &signed.signature, &other_audience));

        // Clearing the session retires the key and disables signing.
        service.clear_session();
        assert!(service.signing_public_key().is_none());
        assert!(service
            .sign_request("POST", "/api/chat/send", "10.126.126.2", body)
            .is_none());
    }

    #[test]
    fn a_session_cannot_open_before_a_signing_key_exists() {
        let service = ChatService::new();
        service.set_virtual_ip("10.126.126.1".to_string());
        let error = service
            .set_session(
                "a".repeat(CHAT_TOKEN_HEX_BYTES),
                1,
                "local".to_string(),
                "local".to_string(),
                None,
                Vec::new(),
            )
            .expect_err("session must require a signing key");
        assert!(error.contains("签名密钥"));
    }

    #[test]
    fn token_validation_requires_32_bytes_hex() {
        assert!(is_valid_chat_token(&"a".repeat(CHAT_TOKEN_HEX_BYTES)));
        assert!(!is_valid_chat_token(&"a".repeat(CHAT_TOKEN_HEX_BYTES - 1)));
        assert!(!is_valid_chat_token(&format!(
            "{}g",
            "a".repeat(CHAT_TOKEN_HEX_BYTES - 1)
        )));
    }

    #[test]
    fn token_comparison_is_exact() {
        assert!(constant_time_eq(b"abc", b"abc"));
        assert!(!constant_time_eq(b"abc", b"abd"));
        assert!(!constant_time_eq(b"abc", b"abc\0"));
    }

    #[test]
    fn identity_map_rejects_duplicate_or_loopback_ips() {
        assert!(build_identity_map(
            &identity("10.126.126.1", "one"),
            vec![identity("10.126.126.1", "two")],
        )
        .is_err());
        assert!(build_identity_map(&identity("127.0.0.1", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("169.254.1.1", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("224.0.0.1", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("10.126.125.1", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("192.168.1.10", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("8.8.8.8", "one"), Vec::new()).is_err());
        assert!(build_identity_map(&identity("2001:db8::1", "one"), Vec::new()).is_err());
        assert!(build_identity_map(
            &identity("10.126.126.1", "one"),
            vec![identity("10.126.126.2", "one")],
        )
        .is_err());
    }

    #[test]
    fn message_ids_are_bound_to_the_authoritative_sender() {
        assert!(is_message_id_for_player("msg-player-123", "player"));
        assert!(is_message_id_for_player("recall-player-123", "player"));
        assert!(!is_message_id_for_player("msg-other-123", "player"));
        assert!(!is_message_id_for_player("msg-player-", "player"));
    }

    #[test]
    fn session_rejects_epoch_rollback_and_equivocation() {
        let service = ChatService::new();
        service.set_virtual_ip("10.126.126.1".to_string());
        service.ensure_signing_key().expect("signing key");
        service
            .set_session(
                "a".repeat(CHAT_TOKEN_HEX_BYTES),
                2,
                "local".to_string(),
                "Local".to_string(),
                Some("local".to_string()),
                vec![identity("10.126.126.2", "peer")],
            )
            .unwrap();
        assert!(service
            .set_session(
                "b".repeat(CHAT_TOKEN_HEX_BYTES),
                1,
                "local".to_string(),
                "Local".to_string(),
                Some("local".to_string()),
                vec![identity("10.126.126.2", "peer")],
            )
            .is_err());
        assert!(service
            .set_session(
                "b".repeat(CHAT_TOKEN_HEX_BYTES),
                2,
                "local".to_string(),
                "Local".to_string(),
                Some("local".to_string()),
                vec![identity("10.126.126.2", "peer")],
            )
            .is_err());
    }

    #[test]
    fn history_is_bounded_by_total_bytes() {
        let messages = Arc::new(RwLock::new(VecDeque::new()));
        let bytes = Arc::new(RwLock::new(0));
        let (tx, _) = broadcast::channel(8);
        let count = MAX_HISTORY_BYTES / 300_000 + 2;
        for index in 0..count {
            let message = ChatMessage {
                id: format!("{index}"),
                player_id: "one".to_string(),
                player_name: "one".to_string(),
                content: "x".repeat(300_000),
                message_type: MessageType::Text,
                timestamp: index as u64,
                image_data: None,
                recipient_id: None,
            };
            assert!(store_message(&messages, &bytes, &tx, message));
        }
        assert!(*bytes.read() <= MAX_HISTORY_BYTES);
        assert!(messages.read().len() < count);
    }

    #[test]
    fn duplicate_message_ids_are_not_stored_twice() {
        let messages = Arc::new(RwLock::new(VecDeque::new()));
        let bytes = Arc::new(RwLock::new(0));
        let (tx, _) = broadcast::channel(8);
        let message = ChatMessage {
            id: "msg-one-1".to_string(),
            player_id: "one".to_string(),
            player_name: "one".to_string(),
            content: "hello".to_string(),
            message_type: MessageType::Text,
            timestamp: 1,
            image_data: None,
            recipient_id: None,
        };
        assert!(store_message(&messages, &bytes, &tx, message.clone()));
        assert!(!store_message(&messages, &bytes, &tx, message));
        assert_eq!(messages.read().len(), 1);
    }

    #[tokio::test]
    async fn stopping_service_clears_session_history_and_bind_ip() {
        let service = ChatService::new();
        service.set_virtual_ip("10.126.126.1".to_string());
        service.ensure_signing_key().expect("signing key");
        service
            .set_session(
                "a".repeat(CHAT_TOKEN_HEX_BYTES),
                1,
                "local".to_string(),
                "Local".to_string(),
                Some("local".to_string()),
                Vec::new(),
            )
            .unwrap();
        assert!(service.add_local_message(ChatMessage {
            id: "msg-local-1".to_string(),
            player_id: "local".to_string(),
            player_name: "Local".to_string(),
            content: "hello".to_string(),
            message_type: MessageType::Text,
            timestamp: 1,
            image_data: None,
            recipient_id: None,
        }));

        service.stop_server().await;

        assert!(service.get_chat_token().is_none());
        assert!(service.get_virtual_ip().is_none());
        assert!(service.get_local_messages(None).is_empty());
        assert!(service.signing_public_key().is_none());
    }

    #[tokio::test]
    async fn lobby_reset_preserves_the_reserved_signaling_identity() {
        let service = ChatService::new();
        let before = service.signaling_identity().expect("signaling identity");
        service.set_virtual_ip("10.126.126.1".to_string());

        service.reset_for_lobby().await;

        assert_eq!(service.signaling_identity().unwrap(), before);
        assert!(service.get_chat_token().is_none());
        assert!(service.get_virtual_ip().is_none());
    }

    #[tokio::test]
    async fn auth_baseline_reset_allows_restarted_server_epoch() {
        let service = ChatService::new();
        service.set_virtual_ip("10.126.126.1".to_string());
        let public_key = service.ensure_signing_key().expect("key generation");
        service
            .set_session(
                "a".repeat(CHAT_TOKEN_HEX_BYTES),
                7,
                "local".to_string(),
                "local".to_string(),
                Some("local".to_string()),
                Vec::new(),
            )
            .expect("old session");

        service.reset_auth_baseline().await;
        service
            .set_session(
                "b".repeat(CHAT_TOKEN_HEX_BYTES),
                1,
                "local".to_string(),
                "local".to_string(),
                Some("local".to_string()),
                Vec::new(),
            )
            .expect("new server baseline");

        let restarted_token = "b".repeat(CHAT_TOKEN_HEX_BYTES);
        assert_eq!(
            service.signing_public_key().as_deref(),
            Some(public_key.as_str())
        );
        assert_eq!(
            service.get_chat_token().as_deref(),
            Some(restarted_token.as_str())
        );
    }

    #[test]
    fn request_identity_fields_do_not_authorize_recall() {
        let state = AppState {
            signer: Arc::new(RwLock::new(None)),
            local_messages: Arc::new(RwLock::new(VecDeque::from([ChatMessage {
                id: "target".to_string(),
                player_id: "owner".to_string(),
                player_name: "Owner".to_string(),
                content: "hello".to_string(),
                message_type: MessageType::Text,
                timestamp: unix_seconds(),
                image_data: None,
                recipient_id: None,
            }]))),
            history_bytes: Arc::new(RwLock::new(0)),
            message_tx: broadcast::channel(8).0,
            session: Arc::new(RwLock::new(Some(ChatSession {
                token: "a".repeat(CHAT_TOKEN_HEX_BYTES),
                epoch: 1,
                identities: HashMap::new(),
                peers_by_key: HashMap::new(),
                local_identity: identity("10.126.126.1", "owner"),
                host_id: Some("owner".to_string()),
            }))),
            rate_limiter: Arc::new(Mutex::new(HashMap::new())),
            replay_guard: Arc::new(Mutex::new(ReplayGuard::new())),
            attachments: Arc::new(RwLock::new(HashMap::new())),
        };
        let request = SendMessageRequest {
            id: None,
            player_id: "owner".to_string(),
            player_name: "Owner".to_string(),
            content: "target".to_string(),
            message_type: MessageType::Recall,
            image_data: None,
            recipient_id: None,
        };
        assert!(validate_request(&request, &identity("10.126.126.2", "attacker"), &state).is_err());
    }

    #[test]
    fn attachment_metadata_is_bounded_and_rejects_path_syntax() {
        let valid = ChatAttachmentMeta {
            id: "att-123456789abc".to_string(),
            name: "meeting.mp3".to_string(),
            mime: "audio/mpeg".to_string(),
            size: 4096,
        };
        assert!(valid_attachment_meta(&valid));
        assert!(!valid_attachment_meta(&ChatAttachmentMeta {
            name: "../secret.txt".into(),
            ..valid.clone()
        }));
        assert!(!valid_attachment_meta(&ChatAttachmentMeta {
            size: MAX_CHAT_ATTACHMENT_BYTES + 1,
            ..valid.clone()
        }));
        assert!(!valid_attachment_meta(&ChatAttachmentMeta {
            mime: "audio/mpeg; charset=utf-8".into(),
            ..valid
        }));
    }
}
