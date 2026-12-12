package com.linevoz.com;

/** Shared policy for release metadata and the package parsed by Android. */
final class UpdatePolicy {
    private UpdatePolicy() {}

    static boolean due(long now, long last) {
        return last <= 0 || now < last || now - last >= 12L * 60 * 60 * 1000;
    }

    static boolean stable(String tag, boolean draft, boolean prerelease) {
        return !draft && !prerelease && tag != null && tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+");
    }

    static boolean eligible(long installed, long candidate, int sdk, int minSdk) {
        return installed > 0 && candidate > installed && minSdk > 0 && minSdk <= sdk;
    }

    static boolean matches(String expected, String actual) {
        return expected != null && expected.matches("[a-fA-F0-9]{64}") && expected.equalsIgnoreCase(actual);
    }

    static boolean trusted(String installedPackage, String candidatePackage,
                           long installedCode, long candidateCode, long expectedCode,
                           String installedCert, String candidateCert) {
        return "com.linevoz.com".equals(installedPackage) && installedPackage.equals(candidatePackage)
                && installedCode > 0 && candidateCode > installedCode && candidateCode == expectedCode
                && matches(installedCert, candidateCert);
    }
}
