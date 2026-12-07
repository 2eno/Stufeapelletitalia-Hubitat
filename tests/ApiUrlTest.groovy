// Run: java -cp <groovy-jars> groovy.ui.GroovyMain tests/ApiUrlTest.groovy   (see README, "Tests")
// Extracts the pure static helpers from the driver and checks them (no Hubitat runtime needed).
String src = new File(new File(getClass().protectionDomain.codeSource.location.path).parentFile.parent, "drivers/stufe-a-pellet-italia.groovy").text
String code = ["static boolean isValidApiUrl", "static String shorten"].collect { sig ->
    int i = src.indexOf(sig); int j = src.indexOf("\n}\n", i); src.substring(i, j + 3)
}.join("\n")
def h = new GroovyShell().parse(code + "\nthis")
int fails = 0
void check(boolean ok, String msg) { if (!ok) { println "FAIL: ${msg}"; throw new AssertionError(msg) } else println "ok: ${msg}" }

["https://stufepelletitalia.agua-iot.com", "https://x.example.com/", "HTTPS://Host.io:8443/api", " https://a.b/path "].each {
    check(h.isValidApiUrl(it), "valid ${it}")
}
["http://x", "http://stufepelletitalia.agua-iot.com", "https://", "https:///path", "htps://x.com", "ftp://x.com",
 "x.com", "", "   ", null, "https://user:pw@evil.com", "https:// x.com", "https://:443"].each {
    check(!h.isValidApiUrl(it), "invalid ${it}")
}
check(h.shorten("a" * 500).length() <= 201, "shorten truncates")
check(h.shorten(null) == "", "shorten null")
println "ALL OK"
