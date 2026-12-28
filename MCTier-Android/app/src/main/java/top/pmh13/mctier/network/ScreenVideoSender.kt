package top.pmh13.mctier.network

import android.util.Log
import org.webrtc.RtpParameters.DegradationPreference
import org.webrtc.RtpSender

/** Apply after negotiation. Null quality means relaying another device's track. */
internal fun RtpSender.configureScreenVideo(quality: ScreenShareQuality?) {
    for (preference in listOf(DegradationPreference.MAINTAIN_RESOLUTION, DegradationPreference.BALANCED)) {
        // A rejected transaction needs a fresh parameters object on the next attempt.
        val applied = runCatching {
            val params = parameters
            params.degradationPreference = preference
            if (quality != null) {
                params.encodings.forEach { encoding ->
                    encoding.maxBitrateBps = quality.maxBitrate()
                    encoding.maxFramerate = quality.frameRate
                }
            }
            setParameters(params)
        }.getOrDefault(false)
        if (applied) return
    }
    Log.w("ScreenVideoSender", "Screen quality hints unavailable; using negotiated defaults")
}
