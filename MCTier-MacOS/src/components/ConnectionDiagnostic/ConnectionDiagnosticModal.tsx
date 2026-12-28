import React from 'react';
import { Modal, Button, Tag, Spin, Empty, Progress } from 'antd';
import { useTranslation } from 'react-i18next';
import { tl } from '../../i18n';
import { useAppStore } from '../../stores/appStore';
import type { PeerQuality } from '../../services/lobby/peerQuality';

interface ConnectionDiagnosticModalProps {
  visible: boolean;
  onClose: () => void;
  samples: Record<string, PeerQuality>;
  connectionTypes: Record<string, string>;
  loading: boolean;
  onRefresh: () => void;
}

// Use the same completed round as the lobby and HUD. Opening this dialog is
// not another failed probe and must not change a player's reachability.
export const ConnectionDiagnosticModal: React.FC<ConnectionDiagnosticModalProps> = ({
  visible, onClose, samples, connectionTypes, loading, onRefresh,
}) => {
  useTranslation();
  const players = useAppStore(state => state.players);
  const currentPlayerId = useAppStore(state => state.currentPlayerId);
  if (!visible) return null;
  const rows = players.flatMap(({ id, name, virtualIp: ip }) => {
    if (id === currentPlayerId || !ip) return [];
    const sample = samples[ip];
    return [{
      name, ip, connType: connectionTypes[ip] ?? 'unknown',
      latency: sample?.latencyMs ?? null,
      estimated: sample?.estimated === true,
      // Failed TCP checks do not measure packet loss on an established route.
      loss: sample?.status === 'online' ? sample.lossRate : 0,
      measured: sample?.status === 'online' || sample?.status === 'unreachable',
    }];
  });

  // 整体评分与建议
  const reachable = rows.filter((r) => !r.estimated && typeof r.latency === 'number');
  const relayCount = rows.filter((r) => r.connType === 'relay').length;
  const offlineCount = rows.filter(r => r.measured && r.latency === null).length;
  const noSample = rows.filter(r => !r.measured).length;
  const avgLatency =
    reachable.length > 0
      ? Math.round(reachable.reduce((s, r) => s + (r.latency || 0), 0) / reachable.length)
      : null;
  const hasMeasurements = reachable.length + offlineCount > 0;
  const maxLoss = reachable.reduce((m, r) => Math.max(m, r.loss), 0);

  // 探测不可达会降低连接诊断分数，但不代表信令大厅成员已离开。
  // 评分（0~100）：基础100，中继/高延迟/丢包/探测不可达扣分
  let score = 100;
  if (avgLatency !== null) {
    if (avgLatency > 200) score -= 30;
    else if (avgLatency > 100) score -= 15;
  }
  score -= reachable.filter(r => r.connType === 'relay').length * 12;
  score -= offlineCount * 20;
  score -= Math.min(30, maxLoss);
  score = Math.max(0, Math.min(100, score));

  const suggestions: string[] = [];
  if (rows.length === 0) {
    // no-op
  } else {
    if (rows.some(r => r.estimated)) {
      suggestions.push(tl('≈ 为中继路径估算值，不计入平均延迟或评分。', '≈ marks a relay estimate, excluded from the average and score.'));
    }
    if (relayCount > 0)
      suggestions.push(
        tl(
          `${relayCount} 位成员通过中继连接。若希望直连，可在高级设置中检查是否禁用了 P2P 或 UDP 打洞。`,
          `${relayCount} member(s) use a relay. For direct connections, check whether P2P or UDP hole punching is disabled in Advanced Settings.`
        )
      );
    if (avgLatency !== null && avgLatency > 150)
      suggestions.push(
        tl(
          '平均延迟偏高。可尝试更换更近的 EasyTier 节点，或开启「延迟优先」。',
          'Average latency is high. Try a closer EasyTier node or enable "Latency first".'
        )
      );
    if (maxLoss >= 10)
      suggestions.push(
        tl(
          '存在明显丢包，建议检查本地网络/WiFi 信号，或改用有线网络。',
          'Noticeable packet loss. Check your local network/Wi-Fi or use a wired connection.'
        )
      );
    if (offlineCount > 0)
      suggestions.push(
        tl(
          `${offlineCount} 位成员的虚拟 IP 聊天端口探测暂时超时；这不代表对方已离开大厅，也不能单独据此判断语音状态。`,
          `${offlineCount} member(s)' virtual-IP chat-port probes timed out. This does not mean they left the lobby or determine voice status.`
        )
      );
    if (noSample) suggestions.push(tl('部分成员暂无测量数据，请稍后重新诊断。', 'Some measurements are unavailable. Try again later.'));
    if (suggestions.length === 0)
      suggestions.push(
        tl('连接质量良好，无需调整。', 'Connection quality is good. No action needed.')
      );
  }

  const scoreColor = score >= 80 ? '#52c41a' : score >= 50 ? '#faad14' : '#ff4d4f';

  return (
    <Modal
      open={visible}
      onCancel={onClose}
      title={tl('连接诊断', 'Connection Diagnostics')}
      width={560}
      footer={[
        <Button key="rescan" onClick={onRefresh} loading={loading} disabled={!rows.length}>
          {tl('重新诊断', 'Re-run')}
        </Button>,
        <Button key="close" type="primary" onClick={onClose}>
          {tl('关闭', 'Close')}
        </Button>,
      ]}
    >
      {loading && rows.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '32px 0' }}>
          <Spin tip={tl('正在诊断连接质量…', 'Diagnosing...')} />
        </div>
      ) : rows.length === 0 ? (
        <Empty description={tl('暂无其他成员可诊断', 'No other members to diagnose')} />
      ) : (
        <>
          <div style={{ display: 'flex', alignItems: 'center', gap: 16, marginBottom: 16 }}>
            <Progress
              type="dashboard"
              percent={hasMeasurements ? score : 0}
              size={90}
              strokeColor={scoreColor}
              format={(p) => <span style={{ color: scoreColor, fontWeight: 700 }}>{hasMeasurements ? p : '—'}</span>}
            />
            <div style={{ fontSize: 13, color: 'rgba(255,255,255,0.8)', lineHeight: 1.9 }}>
              <div>
                {tl('成员', 'Members')}：{rows.length}
                {'\u3000'}
                {tl('直连', 'P2P')}：{rows.filter(r => r.connType === 'p2p').length}
                {'\u3000'}
                {tl('中继', 'Relay')}：{relayCount}
              </div>
              <div>
                {tl('平均延迟', 'Avg latency')}：{avgLatency !== null ? `${avgLatency}ms` : '—'}
                {'\u3000'}
                {tl('最高丢包', 'Max loss')}：{reachable.length ? `${maxLoss}%` : '—'}
              </div>
              <div>
                {tl('探测超时', 'Probe timeout')}：{offlineCount}
              </div>
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: 14 }}>
            {rows.map((r) => (
              <div
                key={r.ip}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: 10,
                  border: '1px solid rgba(255,255,255,0.12)',
                  borderRadius: 8,
                  padding: '8px 12px',
                }}
              >
                <div
                  style={{
                    minWidth: 0,
                    flex: 1,
                    fontWeight: 600,
                    whiteSpace: 'nowrap',
                    overflow: 'hidden',
                    textOverflow: 'ellipsis',
                  }}
                >
                  {r.name}
                </div>
                {r.connType === 'p2p' && <Tag color="green">{tl('直连', 'P2P')}</Tag>}
                {r.connType === 'relay' && <Tag color="gold">{tl('中继', 'Relay')}</Tag>}
                {r.connType === 'unknown' && <Tag>{tl('未知', 'Unknown')}</Tag>}
                <Tag
                  color={
                    !r.measured || r.estimated ? 'default' : r.latency === null
                      ? 'red'
                      : r.latency < 80
                        ? 'green'
                        : r.latency < 200
                          ? 'gold'
                          : 'orange'
                  }
                >
                  {!r.measured ? tl('检测中', 'Checking') : r.latency === null ? tl('探测超时', 'Probe timeout') : `${r.estimated ? '≈' : ''}${r.latency}ms`}
                </Tag>
                {r.loss > 0 && (
                  <Tag color="volcano">
                    {tl('丢包', 'Loss')} {r.loss}%
                  </Tag>
                )}
              </div>
            ))}
          </div>

          <div style={{ fontSize: 12, color: 'rgba(255,255,255,0.6)', marginBottom: 12 }}>
            {tl(
              '直连优先使用 EasyTier 延迟，中继优先使用聊天端口的 TCP 实测延迟。连续三轮都无法确认可达才显示超时，不代表成员已离开大厅。',
              'Direct links prefer EasyTier RTT; relayed links prefer measured chat-port TCP RTT. Three failed rounds indicate a timeout, not that a member has left.'
            )}
          </div>
          <div
            style={{
              background: 'rgba(124,207,0,0.08)',
              border: '1px solid rgba(124,207,0,0.25)',
              borderRadius: 8,
              padding: '10px 12px',
            }}
          >
            <div style={{ fontWeight: 600, fontSize: 13, marginBottom: 6, color: '#7ccf00' }}>
              {tl('优化建议', 'Suggestions')}
            </div>
            {suggestions.map((s, i) => (
              <div
                key={i}
                style={{ fontSize: 12, color: 'rgba(255,255,255,0.8)', lineHeight: 1.7 }}
              >
                · {s}
              </div>
            ))}
          </div>
        </>
      )}
    </Modal>
  );
};
