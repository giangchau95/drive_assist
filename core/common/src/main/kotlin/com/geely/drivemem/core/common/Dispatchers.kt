package com.geely.drivemem.core.common

import javax.inject.Qualifier

/** Which coroutine dispatcher to inject. Lets tests swap in a test dispatcher. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val dispatcher: DaDispatchers)

enum class DaDispatchers { Default, IO }

/** Long-lived scope for work that must outlive a screen (OTA checks, later the engine). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
