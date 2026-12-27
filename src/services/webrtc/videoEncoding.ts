import { screenBitrate, type ScreenShareQuality } from '../screenShare/quality';

// WebRTC chooses the actual encoder. Never remove codecs, rewrite SDP, or rely
// on a GPU being present. A driver query must not hold up the answer indefinitely.
export async function preferEfficientVideo(
  pc: RTCPeerConnection,
  offer: string,
  quality?: ScreenShareQuality
): Promise<void> {
  if (!/^a=rtpmap:\d+ H264\/90000\s*$/im.test(offer)) return;
  let cancelTimer: (() => void) | undefined;
  try {
    const capabilities = navigator.mediaCapabilities;
    if (!capabilities?.encodingInfo || !pc.getTransceivers) return;
    const transceiver = pc.getTransceivers().find(t => t.sender.track?.kind === 'video');
    if (!transceiver?.setCodecPreferences) return;
    const codecs = RTCRtpSender.getCapabilities('video')?.codecs;
    const isAvc = (c: RTCRtpCodec) => c.mimeType.toLowerCase() === 'video/h264';
    if (!codecs?.some(isAvc) || isAvc(codecs[0])) return;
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
      transceiver.setCodecPreferences([...codecs.filter(isAvc), ...codecs.filter(c => !isAvc(c))]);
    }
  } catch {
    // Older WebViews and drivers can reject the query or the preference list.
  } finally {
    cancelTimer?.();
  }
}

export async function tuneVideoSenders(
  pc: RTCPeerConnection,
  limits: { maxBitrate?: number; maxFramerate?: number } = {}
): Promise<void> {
  for (const sender of pc.getSenders?.() ?? []) {
    if (sender.track?.kind !== 'video') continue;
    for (const preference of ['maintain-framerate', 'balanced'] as const) {
      try {
        const params = sender.getParameters();
        params.degradationPreference = preference;
        // Preserve the negotiated encoding count, RID, and any existing scaling.
        for (const encoding of params.encodings ?? []) Object.assign(encoding, limits);
        await sender.setParameters(params);
        break;
      } catch {
        // Retry with a fresh transaction ID. Never fail the call for a hint.
        if (pc.signalingState === 'closed') break;
      }
    }
  }
}
