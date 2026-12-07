// Run: java -cp groovy-4.0.29.jar:groovy-json-4.0.29.jar groovy.ui.GroovyMain tests/formula_hardening_test.groovy
import groovy.json.JsonSlurper

def warns = []
def log = [warn: { warns << it.toString() }, debug: {}, info: {}, error: { warns << it.toString() }, trace: {}]
def logProxy = new Expando(warn: { warns << it.toString() }, debug: {}, info: {}, error: { warns << it.toString() }, trace: {})
def writes = []

def binding = new Binding([
    metadata: { Closure c -> }, log: logProxy,
    device: new Expando(displayName: "Stove"),
    state: [regs: [:]], settings: [email: "a", password: "b"], location: null
])
def src = new File("drivers/stufe-a-pellet-italia.groovy").text
def shell = new GroovyShell(binding)
// stub for the Hubitat-provided HTTP exception class
shell.classLoader.parseClass("package groovyx.net.http\nclass HttpResponseException extends Exception { def response }")
Script drv = shell.parse(src)
drv.metaClass.asyncApi = { Object... a -> writes << a }
drv.run()

int fails = 0
def check = { String name, boolean ok -> if (!ok) { fails++; println "FAIL: $name" } else println "ok:   $name" }
def ev = { String e -> drv.invokeMethod("evalFormula", e) }
def threw = { String e -> try { ev(e); false } catch (IllegalArgumentException x) { true } }

// existing behaviour unchanged
check("2**10", ev("2**10") == 1024)
check("1<<4", ev("1<<4") == 16)
check("0xFF", ev("0xFF") == 255)
check("(10+5)/3", ev("(10+5)/3") == 5)
check("-3 + ~0", ev("-3 + ~0") == -4)
check("2**-1", ev("2**-1") == 0.5)
check("not not 1", ev("not not 1") == 1)
check("IF", ev("IF(1,2,3)") == 2)
check("tern", ev("5 if 1 > 0 else 7") == 5)
check("1.5e2", ev("1.5e2") == 150)
check("2**64", ev("2**64") == new BigDecimal("18446744073709551616"))
check("1<<63", ev("1<<63") == Long.MIN_VALUE)

// hardening
check("2**99999999 rejected", threw("2**99999999"))
check("1<<1000 rejected", threw("1<<1000"))
check("1>>-1 rejected", threw("1>>-1"))
check("0x rejected", threw("0x + 1"))
check("deep parens rejected", threw("(" * 200 + "1" + ")" * 200))
check("deep unary rejected", threw("-" * 500 + "1"))
check("many tokens rejected", threw((["1"] * 600).join("+")))

// writeRegisters / commands
drv.metaClass.state = null
def st = [regs: [temp_air_set: [o: 1, m: 255, fi: "# / 0", mn: 5, mx: 30], power_set: [o: 2, m: 255, fi: "#"]], idDevice: "d", idProduct: "p", appUuid: "u", appRegistered: true, token: "t"]
binding.setVariable("state", st)
warns.clear(); writes.clear()
drv.invokeMethod("writeRegisters", [[temp_air_set: 20], false, "t"] as Object[])
check("division by 0 -> warn, no write", warns.size() == 1 && writes.isEmpty())
println "   " + warns

warns.clear()
drv.invokeMethod("setHeatingSetpoint", [null] as Object[])
check("setHeatingSetpoint(null) warns", warns.size() == 1 && writes.isEmpty())
println "   " + warns
warns.clear()
drv.invokeMethod("setPowerLevel", [null] as Object[])
check("setPowerLevel(null) warns", warns.size() == 1 && writes.isEmpty())
warns.clear()
drv.invokeMethod("setPowerLevel", ["abc"] as Object[])
check("setPowerLevel('abc') warns", warns.size() == 1 && writes.isEmpty())

binding.setVariable("state", [:])
warns.clear()
drv.invokeMethod("writeRegisters", [[x: 1], false, "t"] as Object[])
check("missing state.regs -> warn", warns.size() == 1 && writes.isEmpty())

// bad formula via writeRegisters
binding.setVariable("state", [regs: [r: [o: 1, m: 255, fi: "2**99999999"]], idDevice: "d", idProduct: "p", appUuid: "u", appRegistered: true, token: "t"])
warns.clear()
drv.invokeMethod("writeRegisters", [[r: 1], false, "t"] as Object[])
check("2**99999999 via write -> warn", warns.size() == 1 && writes.isEmpty())

println fails ? "$fails FAILED" : "ALL PASSED"
System.exit(fails ? 1 : 0)
