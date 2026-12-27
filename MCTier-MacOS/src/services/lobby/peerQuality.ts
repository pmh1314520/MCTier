export interface LinkSample {
  ip: string;
  latencyMs?: number | null;
  lossRate?: number;
  connType?: string;
  rxBytes?: number;
  txBytes?: number;
}

export interface PeerQuality {
  latencyMs: number | null;
  lossRate: number;
  status: 'online' | 'checking' | 'unreachable';
  failures: number;
}

// A chat-port timeout alone is not evidence that the tunnel disappeared.
// A route without a usable RTT is not evidence of a live tunnel either.
export function peerQuality(route?: LinkSample, probe?: LinkSample, previousFailures = 0): PeerQuality {
  const validRoute = typeof route?.latencyMs === 'number' && Number.isFinite(route.latencyMs) &&
    route.latencyMs > 0 && route.lossRate !== 100;
  const sample = validRoute ? route : probe;
  if (typeof sample?.latencyMs === 'number' && Number.isFinite(sample.latencyMs) && sample.latencyMs >= 0) {
    return { latencyMs: sample.latencyMs, lossRate: sample.lossRate ?? 0, status: 'online', failures: 0 };
  }
  // A failed RPC/IPC call supplies no sample: do not count it as packet loss.
  const failures = probe ? Math.min(3, previousFailures + 1) : previousFailures;
  return { latencyMs: null, lossRate: probe?.lossRate ?? 0, failures,
    status: failures >= 3 ? 'unreachable' : 'checking' };
}
