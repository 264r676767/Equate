plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
sourceSets.test { resources.srcDir("../app/src/main/assets") }
dependencies { testImplementation("junit:junit:4.13.2") }
tasks.test {
    testLogging { events("passed", "skipped", "failed") }
}
