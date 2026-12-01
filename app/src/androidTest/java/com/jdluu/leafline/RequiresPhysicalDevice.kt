package com.jdluu.leafline

/**
 * Marks an instrumented test that needs real hardware or a full system image: an
 * installed text-to-speech voice, the vendor's documents picker, or stable timing.
 * The emulator job in CI skips these with `notAnnotation`; run them locally with
 * `scripts/run-instrumented.sh` on a phone.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class RequiresPhysicalDevice
