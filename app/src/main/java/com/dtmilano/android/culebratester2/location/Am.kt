package com.dtmilano.android.culebratester2.location

import com.dtmilano.android.culebratester2.CulebraTesterApplication
import com.dtmilano.android.culebratester2.Holder
import com.dtmilano.android.culebratester2.HolderHolder
import io.ktor.locations.KtorExperimentalLocationsAPI
import io.ktor.locations.Location
import io.swagger.server.models.StatusResponse
import javax.inject.Inject

/**
 * See https://github.com/ktorio/ktor/issues/1660 for the reason why we need the extra parameter
 * in nested classes:
 *
 * "One of the problematic features is nested location classes and nested location objects.
 *
 * What we are thinking of to change:
 *
 * a nested location class should always have a property of the outer class or object
 * nested objects in objects are not allowed
 * The motivation for the first point is the fact that a location class nested to another, makes no
 * sense without the ability to refer to the outer class."
 */
@KtorExperimentalLocationsAPI
@Location("/am")
class Am {

    @Location("/forceStop")
    class ForceStop(
        private val pkg: String,
        private val parent: Am = Am()) {
        private var holder: Holder

        @Inject
        lateinit var holderHolder: HolderHolder

        init {
            CulebraTesterApplication().appComponent.inject(this)
            holder = holderHolder.instance
        }

        /**
         * Runs `am force-stop` through UiAutomation, so as the `shell` user. Started with
         * ProcessBuilder it would run as this app's own uid, which lacks
         * FORCE_STOP_PACKAGES (signature|privileged), and every call would fail with a
         * SecurityException.
         *
         * `am force-stop` prints nothing on success, and UiDevice.executeShellCommand only
         * captures stdout, so any output at all means something went wrong.
         */
        fun response(): StatusResponse {
            return try {
                val output = holder.uiDevice.executeShellCommand("am force-stop $pkg")
                if (output.isBlank()) {
                    StatusResponse(StatusResponse.Status.OK)
                } else {
                    StatusResponse(StatusResponse.Status.ERROR, errorMessage = output.trim())
                }
            } catch (e: Exception) {
                StatusResponse(StatusResponse.Status.ERROR, errorMessage = e.toString())
            }
        }
    }
}