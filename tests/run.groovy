// Test harness for the Hubitat driver (no Hubitat runtime needed).
// Run: groovy tests/run.groovy        (or tests/run.sh if only a Gradle distribution is installed)
// Loads drivers/stufe-a-pellet-italia.groovy as a script and stubs metadata, state, settings, device, log, location.

File driverFile = new File(new File(getClass().protectionDomain.codeSource.location.toURI()).parentFile.parentFile, "drivers/stufe-a-pellet-italia.groovy")
if (!driverFile.exists()) driverFile = new File("drivers/stufe-a-pellet-italia.groovy")

class Log { List lines = []
    def debug(m) { lines << "debug: $m" }; def info(m) { lines << "info: $m" }
    def warn(m) { lines << "warn: $m" }; def error(m) { lines << "error: $m" } }

class Dev { String displayName = "Test stove"; Map current = [:]
    def currentValue(String n) { current[n] } }

def events = []
def log = new Log()
def dev = new Dev()
def binding = new Binding([
    metadata: { Closure c -> },
    state   : [regs: [:], raw: [:]],
    settings: [:],
    device  : dev,
    log     : log,
    location: [temperatureScale: "C", timeZone: TimeZone.getDefault()],
    sendEvent: { Map e -> events << e; dev.current[e.name] = e.value },
    now     : { System.currentTimeMillis() }
])
def shell = new GroovyShell(binding)
// Hubitat provides this exception class; stub it so the driver compiles
shell.classLoader.parseClass("package groovyx.net.http\nclass HttpResponseException extends RuntimeException { def response }")
Script drv = shell.parse(driverFile)
def call = { String name, Object... args -> drv.invokeMethod(name, args) }

int passed = 0, failed = 0
def check = { String name, Closure body ->
    try { body(); passed++ } catch (Throwable t) { failed++; println "FAIL: ${name}: ${t.class.simpleName}: ${t.message}" }
}
def eq = { exp, act -> if (exp != act) throw new AssertionError("expected <${exp}> but was <${act}>") }
def eqNum = { exp, act -> if (act == null || new BigDecimal(exp.toString()).compareTo(new BigDecimal(act.toString())) != 0) throw new AssertionError("expected <${exp}> but was <${act}>") }
def throwsA = { Class cls, Closure body ->
    try { body() } catch (Throwable t) { if (cls.isInstance(t)) return; throw new AssertionError("expected ${cls.simpleName} but got ${t.class.simpleName}") }
    throw new AssertionError("expected ${cls.simpleName} but nothing was thrown")
}
def ev = { String formula -> call("evalFormula", formula) }

// ---------- formula parser ----------
[
  ["# / 2 (#/2 for 41)", "41/2", 20.5], ["integer arithmetic", "2+3*4", 14], ["parentheses", "(2+3)*4", 20],
  ["unary minus", "-5+2", -3], ["power", "2**10", 1024], ["floor division", "7//2", 3], ["floor division negative", "-7//2", -4],
  ["modulo", "256 % 256", 0], ["modulo 300 % 256 (# Mod 256)", "300 % 256", 44],
  ["python modulo negative divisor", "7 % -3", -2], ["python modulo negative dividend", "-7 % 3", 2],
  ["hex literal", "0xFF", 255], ["hex arithmetic", "0x10 + 1", 17],
  ["bit and", "0xF0 & 0x3C", 0x30], ["bit or", "1 | 2", 3], ["bit xor", "5 ^ 1", 4], ["shift left", "1 << 4", 16], ["shift right", "256 >> 4", 16], ["bit not", "~0", -1],
  ["IF true", "IF(1 > 0, 10, 20)", 10], ["IF false", "IF(0, 10, 20)", 20], ["IF nested register-style", "IF(200 > 100, 200 - 256, 200)", -56],
  ["python ternary", "5 if 1 < 2 else 9", 5], ["python ternary else", "5 if 3 < 2 else 9", 9],
  ["comparison chain", "1 < 2 < 3", 1], ["comparison chain false", "1 < 3 < 2", 0], ["equality", "3 == 3", 1], ["not equal", "3 != 3", 0],
  ["and/or/not", "(1 and 0) or not 0", 1], ["&& and ||", "1 && 0 || 1", 1],
  ["int()", "int(7.9)", 7], ["abs()", "abs(-4)", 4], ["round()", "round(2.5)", 2], ["round digits", "round(3.14159, 2)", 3.14],
  ["min/max", "max(1, min(5, 3))", 3], ["float()", "float(3)", 3], ["decimal literal", ".5 * 4", 2], ["exponent literal", "1e2 + 1", 101],
  ["real map formula", "(150 * 0.5) + 10", 85], ["real temperature formula", "# / 2".replace("#", "45"), 22.5],
].each { name, f, exp -> check("formula ${name}") { eqNum(exp, ev(f)) } }

check("division by 0")           { throwsA(ArithmeticException) { ev("1/0") } }
check("modulo by 0")             { throwsA(ArithmeticException) { ev("5 % 0") } }
check("floor division by 0")     { throwsA(ArithmeticException) { ev("5 // 0") } }
check("unknown name")            { throwsA(IllegalArgumentException) { ev("foo + 1") } }
check("unknown function")        { throwsA(IllegalArgumentException) { ev("sqrt(4)") } }
check("unknown character")       { throwsA(IllegalArgumentException) { ev("1 \$ 2") } }
check("unbalanced parenthesis")  { throwsA(IllegalArgumentException) { ev("(1+2") } }
check("trailing garbage")        { throwsA(IllegalArgumentException) { ev("1 2") } }
check("IF wrong arg count")      { throwsA(IllegalArgumentException) { ev("IF(1,2)") } }
check("ternary without else")    { throwsA(IllegalArgumentException) { ev("1 if 1") } }
check("empty formula")           { throwsA(IllegalArgumentException) { ev("") } }
check("tokenize") {
    List t = call("tokenize", "IF(7 >= 0x10, 1.5, x)")
    eq(10, t.size())
    eq(">=", t[3].op); eq(16G, t[4].n as BigDecimal); eq("IF", t[0].id)
}

// ---------- helpers ----------
check("fmtNum integer-valued decimal") { eq("20", call("fmtNum", 20.0G)) }
check("fmtNum decimal")                { eq("20.5", call("fmtNum", 20.50G)) }
check("fmtNum null")                   { eq("null", call("fmtNum", null)) }
check("normalize integer")             { eq(20L, call("normalize", 20.000G)) }
check("normalize rounds to 2 places")  { eq(3.14G, call("normalize", 3.14159G)) }
check("normalize null")                { eq(null, call("normalize", null)) }

// ---------- registers ----------
def setRegs = { Map regs, Map raw = [:], Map sets = [:] ->
    binding.variables.state.regs = regs; binding.variables.state.raw = raw
    binding.variables.settings.clear(); binding.variables.settings.putAll(sets)
    events.clear(); dev.current.clear()
}
def lastEvent = { String n -> events.reverse().find { it.name == n } }

check("regValue mask + formula (# / 2)") {
    setRegs([temp_air_get: [o: 100, m: 0xFF, f: "#/2"]], ["100": 0x1FF]); eqNum(127.5, call("regValue", "temp_air_get")) }
check("regValue default formula") { setRegs([x: [o: 1, m: 0xFFFF]], ["1": 1234]); eq(1234L, call("regValue", "x")) }
check("regValue # Mod 256") { setRegs([x: [o: 1, m: 0xFFFF, f: "# Mod 256"]], ["1": 300]); eq(44L, call("regValue", "x")) }
check("regValue IF formula") { setRegs([x: [o: 1, m: 0xFFFF, f: "IF(# > 127, # - 256, #)"]], ["1": 250]); eq(-6L, call("regValue", "x")) }
check("regValue unknown key") { setRegs([:]); eq(null, call("regValue", "nope")) }
check("regValue missing raw") { setRegs([x: [o: 1, m: 0xFF]], [:]); eq(null, call("regValue", "x")) }
check("regValue reading error fix") { setRegs([x: [o: 1, m: 0xFFFF]], ["1": 0x8000], [readingErrorFix: true]); eq(null, call("regValue", "x")) }
check("regValue reading error not fixed") { setRegs([x: [o: 1, m: 0xFFFF]], ["1": 0x8000]); eq(32768L, call("regValue", "x")) }
check("regValue airTempFix drops >100") { setRegs([temp_air_get: [o: 1, m: 0xFFFF]], ["1": 150], [airTempFix: true]); eq(null, call("regValue", "temp_air_get")) }
check("regValue bad formula returns null") { setRegs([x: [o: 1, m: 0xFF, f: "#/0"]], ["1": 5]); eq(null, call("regValue", "x")) }

check("prepareValue plain") { setRegs([x: [o: 1, m: 0xFF]]); eq(42L, call("prepareValue", "x", 42G, false)) }
check("prepareValue formula_inverse (# * 2)") { setRegs([x: [o: 1, m: 0xFF, fi: "# * 2"]]); eq(41L, call("prepareValue", "x", 20.5G, false)) }
check("prepareValue Mod in inverse") { setRegs([x: [o: 1, m: 0xFF, fi: "# Mod 256"]]); eq(44L, call("prepareValue", "x", 300G, false)) }
check("prepareValue min/max ok") { setRegs([x: [o: 1, m: 0xFF, mn: 10, mx: 30]]); eq(30L, call("prepareValue", "x", 30G, false)) }
check("prepareValue below min") { setRegs([x: [o: 1, m: 0xFF, mn: 10, mx: 30]]); throwsA(IllegalArgumentException) { call("prepareValue", "x", 9G, false) } }
check("prepareValue above max") { setRegs([x: [o: 1, m: 0xFF, mn: 10, mx: 30]]); throwsA(IllegalArgumentException) { call("prepareValue", "x", 31G, false) } }
check("prepareValue raw limit ok") { setRegs([x: [o: 1, m: 0xFF, mn: 10, mx: 50, fi: "# * 2"]]); eq(40L, call("prepareValue", "x", 20G, true)) }
check("prepareValue raw limit exceeded") { setRegs([x: [o: 1, m: 0xFF, mn: 10, mx: 30]]); throwsA(IllegalArgumentException) { call("prepareValue", "x", 31G, true) } }
check("prepareValue hex") { setRegs([x: [o: 1, m: 0xFF, h: true]]); eq(0x85L, call("prepareValue", "x", 85G, false)) }
check("prepareValue division by 0") { setRegs([x: [o: 1, m: 0xFF, fi: "100 / (# - 5)"]]); throwsA(ArithmeticException) { call("prepareValue", "x", 5G, false) } }

def enc = [ENG: ["0": "OFF", "1": "ON"], ITA: ["0": "SPENTO", "1": "ACCESO"]]
check("valueForDescription ENG") { setRegs([s: [o: 1, m: 0xFF, e: enc]]); eqNum(1, call("valueForDescription", "s", "on", "ENG")) }
check("valueForDescription other language") { setRegs([s: [o: 1, m: 0xFF, e: enc]]); eqNum(0, call("valueForDescription", "s", "SPENTO", "ENG")) }
check("valueForDescription number with comma") { setRegs([s: [o: 1, m: 0xFF]]); eqNum(21.5, call("valueForDescription", "s", "21,5", "ENG")) }
check("valueForDescription garbage") { setRegs([s: [o: 1, m: 0xFF]]); eq(null, call("valueForDescription", "s", "abc", "ENG")) }
check("regDescription") { setRegs([s: [o: 1, m: 0xFF, e: enc]], ["1": 1]); eq("ON", call("regDescription", "s", "ENG")) }

// ---------- status mapping (updateAttributes) ----------
def statusRegs = { Map e = null -> [status_get: [o: 1, m: 0xFF] + (e ? [e: e] : [:])] }
def statusCase = { String name, int code, String sw, String mode, String opState, Map e = null ->
    check("status ${name}") {
        setRegs(statusRegs(e), ["1": code]); call("updateAttributes")
        eq(sw, lastEvent("switch").value); eq(mode, lastEvent("thermostatMode").value); eq(opState, lastEvent("thermostatOperatingState").value)
        eq(code as long, lastEvent("stoveStatusCode").value) }
}
statusCase("0 OFF (fallback)", 0, "off", "off", "idle")
statusCase("4 ON heating (fallback)", 4, "on", "heat", "heating")
statusCase("1 START heating", 1, "on", "heat", "heating")
statusCase("6 FINAL CLEANING off", 6, "off", "off", "idle")
statusCase("7 ECO STOP idle", 7, "on", "heat", "idle")
statusCase("10 ALARM treated as off", 10, "off", "off", "idle")
statusCase("11 MEM.ALM idle", 11, "on", "heat", "idle")
statusCase("encoded STANDBY idle", 3, "on", "heat", "idle", [ENG: ["3": "Standby"]])
statusCase("encoded ALLARME (ita) off", 5, "off", "off", "idle", [ENG: ["5": "ALLARM"]])
check("status description uses fallback name") { setRegs(statusRegs(), ["1": 2]); call("updateAttributes"); eq("LOAD PELLETS", lastEvent("stoveStatus").value) }
check("alarm fallback description") {
    setRegs([alarms_get: [o: 2, m: 0xFF]], ["2": 3]); call("updateAttributes"); eq("PELLETS FINISHED", lastEvent("alarm").value) }
check("alarm unknown code") {
    setRegs([alarms_get: [o: 2, m: 0xFF]], ["2": 99]); call("updateAttributes"); eq("Code 99", lastEvent("alarm").value) }
check("room temperature + setpoint") {
    setRegs([temp_air_get: [o: 3, m: 0xFF, f: "#/2"], temp_air_set: [o: 4, m: 0xFF]], ["3": 41, "4": 21]); call("updateAttributes")
    eqNum(20.5, lastEvent("temperature").value); eqNum(21, lastEvent("heatingSetpoint").value) }

println "${passed} passed, ${failed} failed (${passed + failed} cases)"
System.exit(failed ? 1 : 0)
