plugins {
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("io.javalin:javalin:6.7.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.18.4")
    // RollRequest carries Optional fields (§6); Jackson needs this to serialise them.
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jdk8:2.18.4")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.18.4")
    implementation("org.slf4j:slf4j-simple:2.0.17")

    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

application {
    mainClass = "dm.App"
}

// Jackson binds JSON straight into record components by parameter name.
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped") }
}

// Regenerates src/test/resources/sessions/crypt-fight.jsonl after a schema bump.
// Old logs are refused rather than migrated, so the fixture must be reproducible.
tasks.register<JavaExec>("recordFixture") {
    group = "verification"
    description = "Re-records the replay fixture at the current Event.SCHEMA_VERSION"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.replay.FixtureRecorder")
}

// M5 phase 0's tuning harness: real CombatEngine, random dice, a scripted hero, no model.
// Writes docs/evidence/m5-phase3a-harness.md (earlier phases keep theirs in docs/evidence/). --args='--quick' runs a tenth of the samples.
tasks.register<JavaExec>("sim") {
    group = "verification"
    description = "Runs the combat tuning harness and writes its report"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.sim.SimMain")
}

// The Jev trial (docs/specs/2026-12-18-jev-decision-trial-design.md). Both read JEV_API_KEY from
// .env; neither runs in the test suite. --args='--fake-jev' runs the trial with no key.
tasks.register<JavaExec>("stanceTrial") {
    group = "verification"
    description = "Plays generated-site fights with Jev, the tools model or role defaults on stances"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.sim.StanceTrial")
}

tasks.register<JavaExec>("jevProbe") {
    group = "verification"
    description = "Sends one request per Jev use and prints what came back"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.decide.JevProbe")
}

tasks.register<JavaExec>("woodland") {
    group = "application"
    description = "Play The Borrowed Light with a local prototype server and Godot"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.woodland.WoodlandDemo")
}

tasks.register<JavaExec>("vale") {
    group = "application"
    description = "Walk two neighbouring hexes of the Drowned Vale with a local server and Godot"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.woodland.WoodlandDemo")
    systemProperty("emberdelve.vale", "true")
}

tasks.register<JavaExec>("region") {
    group = "application"
    description = "Explore all 37 hexes of the Drowned Vale and plan from the survey"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.woodland.WoodlandDemo")
    systemProperty("emberdelve.region", "true")
}

tasks.register<JavaExec>("clearing") {
    group = "application"
    description = "Play a road fight and return to the Drowned Vale with a local server and Godot"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.ClearingDemo")
}

tasks.register<JavaExec>("expedition") {
    group = "application"
    description = "Play the integrated Vale in Godot with a local keyless server"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dm.ExpeditionDemo")
}
