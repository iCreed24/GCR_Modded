package com.simoneluconi.gccamera.storage;

/** Pure decision rules for interruption handling, shared by app and host tests. */
public final class RollSafetyPolicy {
    private RollSafetyPolicy() {}
    public enum Candidate { ABSENT, INVALID, COMPLETE }
    public enum Recovery { COMMIT_FINAL, PROMOTE_PART, QUARANTINE_PART, RELEASE_EMPTY, BLOCK }
    public static Recovery recovery(boolean directoryAccessible, Candidate fin, Candidate part) {
        if (!directoryAccessible) return Recovery.BLOCK;
        if (fin == Candidate.COMPLETE) return Recovery.COMMIT_FINAL;
        if (fin == Candidate.INVALID) return Recovery.BLOCK;
        if (part == Candidate.COMPLETE) return Recovery.PROMOTE_PART;
        if (part == Candidate.INVALID) return Recovery.QUARANTINE_PART;
        return Recovery.RELEASE_EMPTY;
    }
    public enum Publication { ADOPT, PUBLISH_PENDING, RETRY_PENDING, BLOCK }
    public static Publication publication(boolean pending, boolean ownedPath, boolean valid, boolean sourceVerified) {
        if (!pending) return valid ? Publication.ADOPT : Publication.BLOCK;
        if (!ownedPath) return Publication.BLOCK;
        if (valid) return Publication.PUBLISH_PENDING;
        return sourceVerified ? Publication.RETRY_PENDING : Publication.BLOCK;
    }
    public static long requiredCaptureBytes(long average, long reserve) {
        long bounded = Math.max(0, Math.min(average, 16L * 1024 * 1024));
        return reserve + Math.max(8L * 1024 * 1024, bounded * 2);
    }
}
