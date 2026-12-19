plugins { java }

group = "io.github.gaboron"
java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))
sourceSets.test { java.setSrcDirs(listOf("test/java")) }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

repositories {
    mavenCentral()
    maven("https://jitpack.io") {
        content { includeGroup("com.github.Moriafly.spw-workshop-api") }
    }
}

dependencies {
    // The host provides these at runtime. Keep its classes out of the plugin archive.
    compileOnly("com.github.Moriafly.spw-workshop-api:spw-workshop-api:0.1.0-dev23") {
        isTransitive = false
    }
    compileOnly("org.pf4j:pf4j:3.12.0")
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:2.4.20")
    compileOnly("net.java.dev.jna:jna-platform:5.18.1")
    testImplementation(files(sourceSets.main.get().compileClasspath))
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    systemProperty("java.awt.headless", "true")
}

tasks.jar {
    manifest.attributes(
        "Plugin-Id" to "io.github.gaboron.spwmyfinder",
        "Plugin-Class" to "io.github.gaboron.spwmyfinder.MyFinderPlugin",
        "Plugin-Name" to "SPW MyFinder",
        "Plugin-Description" to "将椒盐音乐当前歌词显示在 MyFinder 顶栏，未运行 MyFinder 时显示桌面歌词",
        "Plugin-Provider" to "GaBoron",
        "Plugin-Open-Source-Url" to "https://github.com/GaBoron/SPW-MyFinder",
        "Plugin-Version" to project.version.toString(),
        "Plugin-Has-Config" to "false"
    )
}

val pluginPackage = tasks.register<Zip>("plugin") {
    group = "build"
    description = "Package the SPW plugin."
    archiveExtension.set("spmod")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    into("classes") { from(tasks.jar.flatMap { it.archiveFile }.map { zipTree(it) }) }
    from("README.md")
}

tasks.register<JavaExec>("finderCheck") {
    group = "verification"
    description = "Load the packaged plugin and send synthetic playback events to a running MyFinder."
    dependsOn(tasks.testClasses, pluginPackage)
    classpath = sourceSets.test.get().runtimeClasspath - sourceSets.main.get().output
    mainClass.set("io.github.gaboron.spwmyfinder.FinderCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(pluginPackage.get().archiveFile.get().asFile.absolutePath)
    })
}
