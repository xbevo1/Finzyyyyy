import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

/**
 * Lists every parser found in the `banks` folder, so adding a bank is adding one file there.
 * The file name must match the parser object name, for example `AdcbParser.kt` -> `object AdcbParser`.
 */
abstract class GenerateBankRegistry : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val banksDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val base = "com.naveenapps.expensemanager.core.banking"
        val parsers = banksDirectory.get().asFile.listFiles().orEmpty()
            .filter { it.name.endsWith("Parser.kt") }
            .map { it.nameWithoutExtension }
            .sorted()
        val target = outputDirectory.get().asFile.resolve(base.replace('.', '/'))
        target.mkdirs()
        target.resolve("RegisteredBankParsers.kt").writeText(
            buildString {
                appendLine("package $base")
                appendLine()
                appendLine("internal val registeredBankParsers: List<BankParser> = listOf(")
                parsers.forEach { appendLine("    $base.banks.$it,") }
                appendLine(")")
            },
        )
    }
}

val generateBankRegistry = tasks.register<GenerateBankRegistry>("generateBankRegistry") {
    banksDirectory.set(
        layout.projectDirectory.dir("src/main/kotlin/com/naveenapps/expensemanager/core/banking/banks"),
    )
    outputDirectory.set(layout.buildDirectory.dir("generated/bankRegistry"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    sourceSets.named("main") { kotlin.srcDir(generateBankRegistry) }
}

dependencies {
    testImplementation(libs.junit4)
}
