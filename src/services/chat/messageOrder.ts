let lastMessageTime = 0;

export function createChatMessageId(playerId: string): string {
  lastMessageTime = Math.max(Date.now(), lastMessageTime + 1);
  return `msg-${playerId}-${lastMessageTime}-${crypto.randomUUID()}`;
}

interface OrderedMessage { id: string; playerId: string; timestamp: number; recipientId?: string }

export function messageOrderTime(message: OrderedMessage): number {
  const prefix = `msg-${message.playerId}-`;
  const match = message.id.startsWith(prefix) ? /^(\d{13})(?:-|$)/.exec(message.id.slice(prefix.length)) : null;
  return match ? Number(match[1]) : message.timestamp;
}

export function compareChatMessages(a: OrderedMessage, b: OrderedMessage): number {
  return messageOrderTime(a) - messageOrderTime(b) || a.id.localeCompare(b.id);
}

// A peer's clock is not a global sequence number. Preserve local arrival slots
// across conversations and senders. Only repair a delayed packet within its
// own sender/recipient stream; a mixed pairwise comparator is not transitive.
export function appendChatMessage<T extends OrderedMessage>(history: readonly T[], incoming: T): T[] {
  const next = [...history, incoming];
  let slot = history.length;
  for (let i = slot - 1; i >= 0; i--) {
    const previous = history[i];
    if (previous.playerId !== incoming.playerId || previous.recipientId !== incoming.recipientId) continue;
    if (messageOrderTime(previous) <= messageOrderTime(incoming)) break;
    next[slot] = previous;
    slot = i;
  }
  next[slot] = incoming;
  return next;
}
