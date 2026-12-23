plugins { kotlin("jvm") version "2.3.0"; application }
repositories { google(); mavenCentral() }
kotlin { compilerOptions { freeCompilerArgs.add("-Xskip-metadata-version-check") } }
sourceSets { main { kotlin.srcDir("gen") } }
dependencies { implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.21.0"); implementation("org.json:json:20240303") }
application { mainClass.set("MainKt") }
