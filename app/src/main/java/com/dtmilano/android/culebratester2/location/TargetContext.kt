package com.dtmilano.android.culebratester2.location

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import com.dtmilano.android.culebratester2.CulebraTesterApplication
import com.dtmilano.android.culebratester2.Holder
import com.dtmilano.android.culebratester2.HolderHolder
import io.ktor.http.HttpStatusCode
import io.ktor.locations.*
import io.ktor.swagger.experimental.HttpException
import io.swagger.server.models.IntentExtra
import io.swagger.server.models.StartActivityBody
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
@Location("/targetContext")
class TargetContext {

    @Location("/startActivity")
    /*inner*/ class StartActivity(private val parent: TargetContext = TargetContext()) {

        class Get(
            private val pkg: String,
            private val cls: String,
            private val uri: String? = null,
            private val parent: StartActivity = StartActivity()
        ) {
            private var holder: Holder

            @Inject
            lateinit var holderHolder: HolderHolder

            init {
                CulebraTesterApplication().appComponent.inject(this)
                holder = holderHolder.instance
            }

            fun response(): StatusResponse {
                val intent = Intent(Intent.ACTION_MAIN)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                intent.component = component(pkg, cls)
                uri?.let {
                    intent.data = Uri.parse(uri)
                }
                return start(holder, intent)
            }
        }

        class Post(private val parent: StartActivity = StartActivity()) {
            private var holder: Holder

            @Inject
            lateinit var holderHolder: HolderHolder

            init {
                CulebraTesterApplication().appComponent.inject(this)
                holder = holderHolder.instance
            }

            fun response(body: StartActivityBody): StatusResponse {
                // Gson leaves absent fields null even where Kotlin says otherwise, so every
                // field is nullable and checked here.
                val pkg = body.pkg.takeUnless { it.isNullOrBlank() } ?: badRequest("pkg is required")
                val cls = body.cls.takeUnless { it.isNullOrBlank() } ?: badRequest("cls is required")
                val intent = Intent(body.action ?: Intent.ACTION_MAIN)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or (body.flags ?: 0)
                intent.component = component(pkg, cls)
                body.uri?.let { intent.data = Uri.parse(it) }
                body.categories?.forEach { intent.addCategory(it) }
                body.extras?.forEachIndexed { i, extra -> putExtra(intent, i, extra) }
                return start(holder, intent)
            }

            private fun putExtra(intent: Intent, i: Int, extra: IntentExtra) {
                val key = extra.key.takeUnless { it.isNullOrEmpty() }
                    ?: badRequest("extras[$i].key is required")
                val type = extra.type ?: badRequest("extras[$i].type is required")
                val value = extra.value ?: badRequest("extras[$i].value is required")
                fun invalid(): Nothing = badRequest("extras[$i] ($key): '$value' is not a valid $type")
                when (type) {
                    "string" -> intent.putExtra(key, value)
                    "boolean" -> intent.putExtra(key, value.toBooleanStrictOrNull() ?: invalid())
                    "int" -> intent.putExtra(key, value.toIntOrNull() ?: invalid())
                    "long" -> intent.putExtra(key, value.toLongOrNull() ?: invalid())
                    "float" -> intent.putExtra(key, value.toFloatOrNull() ?: invalid())
                    "double" -> intent.putExtra(key, value.toDoubleOrNull() ?: invalid())
                    else -> badRequest(
                        "extras[$i] ($key): unknown type '$type'; " +
                                "use string, boolean, int, long, float or double"
                    )
                }
            }
        }

        companion object {
            /** Accepts `.Cls` relative to [pkg], as `am start -n pkg/.Cls` does. */
            internal fun component(pkg: String, cls: String) =
                ComponentName(pkg, if (cls.startsWith(".")) pkg + cls else cls)

            internal fun start(holder: Holder, intent: Intent): StatusResponse {
                holder.targetContext.get()!!.startActivity(intent)
                holder.uiDevice.waitForIdle(5000)
                return StatusResponse(StatusResponse.Status.OK)
            }

            private fun badRequest(message: String): Nothing =
                throw HttpException(HttpStatusCode.BadRequest, message)
        }
    }
}
