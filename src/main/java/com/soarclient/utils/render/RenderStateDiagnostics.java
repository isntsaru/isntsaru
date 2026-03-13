package com.soarclient.utils.render;

import com.soarclient.logger.SoarLogger;

public final class RenderStateDiagnostics {

	private static final boolean ENABLED = false;
	private static int pendingWorldResumeLogs;
	private static int pendingWorldResumePhase;
	private static String pendingWorldResumeReason = "";

	private RenderStateDiagnostics() {
	}

	public static void onSoarCloseRequested(String screenName) {
		log("ui-close-request screen=" + screenName);
	}

	public static void onSoarCloseFinished(String screenName) {
		log("ui-close-finished screen=" + screenName);
	}

	public static void onSetScreen(String fromScreen, String toScreen, boolean awaitingWorldResume) {
		log("set-screen from=" + fromScreen + " to=" + toScreen);
		if (awaitingWorldResume) {
			pendingWorldResumeReason = fromScreen + "->" + toScreen;
			pendingWorldResumeLogs = 4;
			pendingWorldResumePhase = 0;
		}
	}

	public static void logPendingWorldResume(String phase) {
		if (!ENABLED || pendingWorldResumeLogs <= 0) {
			return;
		}

		int frameIndex = (pendingWorldResumePhase / 2) + 1;
		log("world-resume-" + phase + " frame=" + frameIndex + " reason=" + pendingWorldResumeReason);
		pendingWorldResumePhase++;
		pendingWorldResumeLogs--;
		if (pendingWorldResumeLogs <= 0) {
			pendingWorldResumeReason = "";
			pendingWorldResumePhase = 0;
		}
	}

	private static void log(String phase) {
		if (!ENABLED) {
			return;
		}

		SoarLogger.info("RenderState", phase + ' ' + GlStateSnapshot.describeCurrentState());
	}
}
