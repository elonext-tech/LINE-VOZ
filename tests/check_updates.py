"""Exercise the exact Java policy used by the Android client with a JDK, offline."""
import subprocess
import tempfile
from pathlib import Path

source = Path(__file__).resolve().parents[1] / "linevoz-android/app/src/main/java/com/linevoz/com/UpdatePolicy.java"
with tempfile.TemporaryDirectory() as directory:
    test = Path(directory) / "PolicyTest.java"
    test.write_text('''
package com.linevoz.com;
import static com.linevoz.com.UpdatePolicy.*;
class PolicyTest {
    public static void main(String[] args) {
        String pkg = "com.linevoz.com", cert = "ab".repeat(32);
        assert due(10,0);
        assert !due(43200000,1);
        assert due(43200001,1);
        assert stable("v1.3.0", false, false);
        assert !stable("v1.3.0", true, false);
        assert !stable("v1.3.0", false, true);
        assert !stable("v1.3.0-test", false, false);
        assert eligible(4,5,26,26);
        assert !eligible(4,5,25,26);
        assert !eligible(5,5,26,26);
        assert !eligible(6,5,26,26);
        assert matches(cert,cert.toUpperCase());
        assert !matches("abc","abc");
        assert !matches(cert,"cd".repeat(32));
        assert trusted(pkg,pkg,4,5,5,cert,cert);
        assert !trusted(pkg,"wrong",4,5,5,cert,cert);
        assert !trusted(pkg,pkg,4,5,5,cert,"cd".repeat(32));
        assert !trusted(pkg,pkg,4,6,5,cert,cert);
        assert !trusted(pkg,pkg,5,4,4,cert,cert);
    }
}
''')
    subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", directory, source, test], check=True)
    subprocess.run(["java", "-ea", "-cp", directory, "com.linevoz.com.PolicyTest"], check=True)
    print("Política de atualização • 19 verificações JVM aprovadas")
