/**
 * MurmurHash3 (x86, 32-bit, seed 0) over each character's low byte, as signed 32-bit. Devices hash message timestamps
 * the same way for the root of their Merkle trie, so a budget's hash here matches theirs once both hold the same messages.
 */
export function murmur(key: string): number {
  const c1 = 0xcc9e2d51;
  const c2 = 0x1b873593;
  const byte = (index: number) => key.charCodeAt(index) & 0xff;
  const remainder = key.length & 3;
  const blocks = key.length - remainder;
  let h = 0;
  let i = 0;
  for (; i < blocks; i += 4) {
    let k =
      byte(i) | (byte(i + 1) << 8) | (byte(i + 2) << 16) | (byte(i + 3) << 24);
    k = Math.imul(k, c1);
    k = (k << 15) | (k >>> 17);
    h ^= Math.imul(k, c2);
    h = (h << 13) | (h >>> 19);
    h = (Math.imul(h, 5) + 0xe6546b64) | 0;
  }
  let k = 0;
  if (remainder === 3) k ^= byte(i + 2) << 16;
  if (remainder >= 2) k ^= byte(i + 1) << 8;
  if (remainder >= 1) {
    k ^= byte(i);
    k = Math.imul(k, c1);
    k = (k << 15) | (k >>> 17);
    h ^= Math.imul(k, c2);
  }
  h ^= key.length;
  h ^= h >>> 16;
  h = Math.imul(h, 0x85ebca6b);
  h ^= h >>> 13;
  h = Math.imul(h, 0xc2b2ae35);
  h ^= h >>> 16;
  return h | 0;
}

/** The XOR of every timestamp's hash, which is the root of Actual's Merkle trie over them. */
export const hashAll = (timestamps: Iterable<string>, start = 0) => {
  let hash = start;
  for (const timestamp of timestamps) hash ^= murmur(timestamp);
  return hash;
};
