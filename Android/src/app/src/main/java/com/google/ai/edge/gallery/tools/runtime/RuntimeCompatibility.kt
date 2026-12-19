package com.google.ai.edge.gallery.tools.runtime

internal fun supportsArm64Runtime(supportedAbis: Array<String>, osArchitecture: String?): Boolean {
  val x86 =
    supportedAbis.any { it.startsWith("x86", ignoreCase = true) } ||
      osArchitecture.orEmpty().let {
        it.startsWith("x86", ignoreCase = true) || it.startsWith("i686", ignoreCase = true)
      }
  return !x86 && supportedAbis.any { it.equals("arm64-v8a", ignoreCase = true) }
}