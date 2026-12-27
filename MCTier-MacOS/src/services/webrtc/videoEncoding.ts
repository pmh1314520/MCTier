import { screenBitrate, type ScreenShareQuality } from '../screenShare/quality';

// WebRTC chooses the actual encoder. Never remove codecs, rewrite SDP, or rely
// on a GPU being present. A driver query must not hold up the answer indefinitely.
export async function preferEfficientVideo(
  pc: RTCPeerConnection,
  offer: string,
  quality?: ScreenShareQuality
): Promise<RTCRtpSender | undefined> {
  if (!/^a=rtpmap:\d+ H264\/90000\s*$/im.test(offer)) return;
  let cancelTimer: (() => void) | undefined;
  try {
    const capabilities = navigator.mediaCapabilities;
    if (!capabilities?.encodingInfo || !pc.getTransceivers) return;
    const transceiver = pc.getTransceivers().find(t => t.sender.track?.kind === 'video');
    if (!transceiver) return;
    const codecs = RTCRtpSender.getCapabilities('video')?.codecs;
    const isAvc = (c: RTCRtpCodec) => c.mimeType.toLowerCase() === 'video/h264';
    if (!codecs?.some(isAvc)) return;
    const settings = transceiver.sender.track?.getSettings();
    const height = settings?.height || quality?.resolution;
    const framerate = quality?.frameRate || settings?.frameRate;
    // Relays must not use the viewer's local capture resolution or bitrate.
    if (!height || !framerate) return;
    const width = settings?.width || Math.round(height * 16 / 9);
    const bitrate = quality ? screenBitrate(quality) : Math.ceil(width * height * framerate * 0.08);
    const result = await Promise.race([
      capabilities.encodingInfo({
        type: 'webrtc', video: { contentType: 'video/H264', width, height, framerate, bitrate },
      }),
      new Promise<undefined>(resolve => {
        const timer = setTimeout(resolve, 150);
        cancelTimer = () => clearTimeout(timer);
      }),
    ]);
    if (result?.supported && result.smooth && result.powerEfficient && pc.signalingState !== 'closed') {
      if (!isAvc(codecs[0])) {
        transceiver.setCodecPreferences?.([...codecs.filter(isAvc), ...codecs.filter(c => !isAvc(c))]);
      }
      return transceiver.sender;
    }
  } catch {
    // Older WebViews and drivers can reject the query or the preference list.
  } finally {
    cancelTimer?.();
  }
}

export async function tuneVideoSenders(
  pc: RTCPeerConnection,
  limits: { maxBitrate?: number; maxFramerate?: number } = {},
  efficientAvcSender?: RTCRtpSender
): Promise<void> {
  for (const sender of pc.getSenders?.() ?? []) {
    if (sender.track?.kind !== 'video') continue;
    // An answerer's codec order alone does not select its outgoing codec.
    // Only hint at an already negotiated format, on the sender we checked.
    for (const attempt of ['avc', 'framerate', 'balanced'] as const) {
      if (attempt === 'avc' && sender !== efficientAvcSender) continue;
      if (pc.signalingState === 'closed') return;
      try {
        const params = sender.getParameters();
        params.degradationPreference = attempt === 'balanced' ? 'balanced' : 'maintain-framerate';
        if (attempt === 'avc') {
          const codec = params.codecs?.find(c => c.mimeType.toLowerCase() === 'video/h264');
          if (!codec || params.encodings?.length !== 1) continue;
          Object.assign(params.encodings[0], { codec });
        }
        // Preserve the negotiated encoding count, RID, and any existing scaling.
        for (const encoding of params.encodings ?? []) Object.assign(encoding, limits);
        await sender.setParameters(params);
        break;
      } catch {
        // Retry with a fresh transaction ID, first without the codec hint, then
        // without maintain-framerate. Unsupported hints must not fail a call.
      }
    }
  }
}
