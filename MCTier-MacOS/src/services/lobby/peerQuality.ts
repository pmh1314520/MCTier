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
  estimated: boolean;
}

// A chat-port timeout alone is not evidence that the tunnel disappeared.
// A route without a usable RTT is not evidence of a live tunnel either.
export function peerQuality(route?: LinkSample, probe?: LinkSample, previousFailures = 0): PeerQuality {
  // For relays the 2.7 CLI reports a path cost, not an end-to-end RTT.
  // Before a hop has measurements its cost can be 500. Never infer the
  // source from the number alone: a real 1000 ms reply is still a reply.
  const routeMs = route?.latencyMs;
  const probeMs = probe?.latencyMs;
  const validProbe = typeof probeMs === 'number' && Number.isFinite(probeMs) && probeMs >= 0;
  if (typeof routeMs === 'number' && Number.isFinite(routeMs) && routeMs > 0 &&
      route?.lossRate !== 100 && (route?.connType !== 'relay' || !validProbe)) {
    return { latencyMs: routeMs, lossRate: route?.lossRate ?? 0, status: 'online',
      failures: 0, estimated: route?.connType === 'relay' };
  }
  if (validProbe) {
    return { latencyMs: probeMs, lossRate: probe?.lossRate ?? 0, status: 'online',
      failures: 0, estimated: false };
  }
  // A failed RPC/IPC call supplies no sample: do not count it as packet loss.
  const failures = probe ? Math.min(3, previousFailures + 1) : previousFailures;
  return { latencyMs: null, lossRate: probe?.lossRate ?? 0, failures, estimated: false,
    status: failures >= 3 ? 'unreachable' : 'checking' };
}
