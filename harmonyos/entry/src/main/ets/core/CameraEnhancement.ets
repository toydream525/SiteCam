/** Opt in only to optical stabilization; it does not require a digital crop. */
export function enableOpticalStabilization(apiVersion: number, supported: () => boolean, enable: () => void): boolean {
  if (apiVersion < 24) return false;
  try {
    if (!supported()) return false;
    enable();
    return true;
  } catch (_) {
    return false;
  }
}
