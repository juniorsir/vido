package io.github.juniorsir.vido

import io.github.juniorsir.vido.engine.ApkCompatibilityResult
import io.github.juniorsir.vido.engine.ApkInstallValidator
import org.junit.Assert.assertEquals
import org.junit.Test

class ApkInstallValidatorTest {

    private val expectedPkg = "io.github.juniorsir.vido"
    private val releaseCert = setOf("a".repeat(64))
    private val debugCert = setOf("b".repeat(64))

    @Test
    fun `matching package higher version and matching cert returns Compatible`() {
        val result = ApkInstallValidator.evaluate(
            expectedPackage = expectedPkg,
            actualPackage = expectedPkg,
            installedVersionCode = 3L,
            apkVersionCode = 4L,
            installedCertDigests = releaseCert,
            apkCertDigests = releaseCert
        )
        assertEquals(ApkCompatibilityResult.Compatible, result)
    }

    @Test
    fun `matching package equal version and matching cert returns Compatible`() {
        val result = ApkInstallValidator.evaluate(
            expectedPackage = expectedPkg,
            actualPackage = expectedPkg,
            installedVersionCode = 3L,
            apkVersionCode = 3L,
            installedCertDigests = releaseCert,
            apkCertDigests = releaseCert
        )
        assertEquals(ApkCompatibilityResult.Compatible, result)
    }

    @Test
    fun `null or blank package name returns ApkUnreadable`() {
        assertEquals(
            ApkCompatibilityResult.ApkUnreadable,
            ApkInstallValidator.evaluate(
                expectedPackage = expectedPkg,
                actualPackage = null,
                installedVersionCode = 3L,
                apkVersionCode = 4L,
                installedCertDigests = releaseCert,
                apkCertDigests = releaseCert
            )
        )
        assertEquals(
            ApkCompatibilityResult.ApkUnreadable,
            ApkInstallValidator.evaluate(
                expectedPackage = expectedPkg,
                actualPackage = "   ",
                installedVersionCode = 3L,
                apkVersionCode = 4L,
                installedCertDigests = releaseCert,
                apkCertDigests = releaseCert
            )
        )
    }

    @Test
    fun `different package name returns PackageNameMismatch`() {
        val result = ApkInstallValidator.evaluate(
            expectedPackage = expectedPkg,
            actualPackage = "com.example.other",
            installedVersionCode = 3L,
            apkVersionCode = 4L,
            installedCertDigests = releaseCert,
            apkCertDigests = releaseCert
        )
        assertEquals(
            ApkCompatibilityResult.PackageNameMismatch(expected = expectedPkg, actual = "com.example.other"),
            result
        )
    }

    @Test
    fun `older version code returns VersionDowngrade`() {
        val result = ApkInstallValidator.evaluate(
            expectedPackage = expectedPkg,
            actualPackage = expectedPkg,
            installedVersionCode = 3L,
            apkVersionCode = 2L,
            installedCertDigests = releaseCert,
            apkCertDigests = releaseCert
        )
        assertEquals(
            ApkCompatibilityResult.VersionDowngrade(installedCode = 3L, apkCode = 2L),
            result
        )
    }

    @Test
    fun `non overlapping signing certificates return SignatureMismatch`() {
        val result = ApkInstallValidator.evaluate(
            expectedPackage = expectedPkg,
            actualPackage = expectedPkg,
            installedVersionCode = 3L,
            apkVersionCode = 4L,
            installedCertDigests = debugCert,
            apkCertDigests = releaseCert
        )
        assertEquals(ApkCompatibilityResult.SignatureMismatch, result)
    }

    @Test
    fun `empty certificate sets fall back gracefully to Compatible`() {
        assertEquals(
            ApkCompatibilityResult.Compatible,
            ApkInstallValidator.evaluate(
                expectedPackage = expectedPkg,
                actualPackage = expectedPkg,
                installedVersionCode = 3L,
                apkVersionCode = 4L,
                installedCertDigests = emptySet(),
                apkCertDigests = releaseCert
            )
        )
        assertEquals(
            ApkCompatibilityResult.Compatible,
            ApkInstallValidator.evaluate(
                expectedPackage = expectedPkg,
                actualPackage = expectedPkg,
                installedVersionCode = 3L,
                apkVersionCode = 4L,
                installedCertDigests = debugCert,
                apkCertDigests = emptySet()
            )
        )
    }
}
