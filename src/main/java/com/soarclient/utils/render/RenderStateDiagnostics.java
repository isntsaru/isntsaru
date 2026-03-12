package com.soarclient.utils.render;

import com.soarclient.logger.SoarLogger;

public final class RenderStateDiagnostics {

	private static final boolean ENABLED = true;
	private static int pendingWorldResumeLogs;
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
			pendingWorldResumeLogs = 2;
		}
	}

	public static void logPendingWorldResume(String phase) {
		if (!ENABLED || pendingWorldResumeLogs <= 0) {
			return;
		}

		log("world-resume-" + phase + " reason=" + pendingWorldResumeReason);
		pendingWorldResumeLogs--;
		if (pendingWorldResumeLogs <= 0) {
			pendingWorldResumeReason = "";
		}
	}

	private static void log(String phase) {
		if (!ENABLED) {
			return;
		}

		SoarLogger.info("RenderState", phase + ' ' + GlStateSnapshot.describeCurrentState());
	}
}
