/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppLogRecorderTrimTest {

    @Before
    fun setUp() = AppLogRecorder.resetForTest()

    @After
    fun tearDown() = AppLogRecorder.resetForTest()

    @Test(timeout = 10_000)
    fun bufferStopsAtLimit() {
        AppLogRecorder.startRecordingForTest()
        repeat(3_500) { AppLogRecorder.i("Test", "entry $it") }
        assertEquals(3_000, AppLogRecorder.getLogCount())
    }

    @Test(timeout = 10_000)
    fun trimKeepsTheNewestEntries() {
        AppLogRecorder.startRecordingForTest()
        repeat(3_100) { AppLogRecorder.i("Test", "entry $it") }
        val last = AppLogRecorder.lastEntryForTest()
        assertNotNull(last)
        assertTrue(last!!.endsWith("entry 3099"))
    }

    @Test
    fun nothingIsStoredWhileRecordingIsOff() {
        AppLogRecorder.i("Test", "ignored")
        assertEquals(0, AppLogRecorder.getLogCount())
    }

    @Test
    fun belowTheLimitEveryEntryIsKept() {
        AppLogRecorder.startRecordingForTest()
        repeat(10) { AppLogRecorder.w("Test", "entry $it") }
        assertEquals(10, AppLogRecorder.getLogCount())
    }
}

class FaceIdControllerTest {


















}

class FaceUnlockLogTest {




    // lines from a real capture (Xiaomi Redmi 9, Android 16, face.sense service)

    private val client = "{[825] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, " +
        "owner=com.android.systemui, cookie=0, requestId=129, userId=0}"

    private val matched = "10-16 16:59:02.794  2007  2007 V Biometrics/AuthenticationClient: onAuthenticated(true), ID:1, Owner: com.android.systemui, isBP: false, listener: com.android.server.biometrics.sensors.ClientMonitorCallbackConverter@f2f7e81, requireConfirmation: false, user: 0, clientMonitor: {[1181] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, owner=com.android.systemui, cookie=0, requestId=201, userId=0}"
    private val timedOut = "10-16 16:58:57.286  2007  2007 V Biometrics/AuthenticationClient: onAuthenticated(false), ID:0, Owner: com.android.systemui, isBP: false, listener: com.android.server.biometrics.sensors.ClientMonitorCallbackConverter@a6e0392, requireConfirmation: false, user: 0, clientMonitor: {[1179] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, owner=com.android.systemui, cookie=0, requestId=200, userId=0}"
    private val finishedAfterTimeout = "10-16 16:58:57.293  2007  2007 D BiometricScheduler: [Finishing] {[1179] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, owner=com.android.systemui, cookie=0, requestId=200, userId=0}, success: true"
    private val fingerprintMatched = "10-16 16:46:32.904  2007  3690 V Biometrics/AuthenticationClient: onAuthenticated(true), ID:744165582, Owner: com.android.systemui, isBP: false, listener: com.android.server.biometrics.sensors.ClientMonitorCallbackConverter@9131d9e, requireConfirmation: false, user: 0, clientMonitor: {[1160] com.android.server.biometrics.sensors.fingerprint.aidl.FingerprintAuthenticationClient, proto=3, owner=com.android.systemui, cookie=0, requestId=279, userId=0}"









    private val appStart = "10-16 23:42:23.571  2007  2007 D BiometricScheduler: [Started] {[1561] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, owner=com.android.settings, cookie=1322052366, requestId=15, userId=0}"
    private val lockStart = "10-16 17:03:04.774  2007  2007 D BiometricScheduler: [Started] {[1500] com.android.server.biometrics.sensors.face.sense.FaceAuthenticationClient, proto=3, owner=com.android.systemui, cookie=1, requestId=3, userId=0}"
    private val appUnlocked = "10-16 23:42:28.310  2007  6040 D AppLockManagerService: unlockPackage: packageName = com.google.android.gm, userId = 0"
    private val appRequired = "10-16 23:42:23.522  2007  5173 D AppLockManagerService: requireUnlock = true"
    private val appNotRequired = "10-16 23:42:22.279  2007  5748 D AppLockManagerService: requireUnlock = false"






    private val miuiStart = "10-16 23:54:38.960  3929  4071 D miui.face.FaceService: authenticate, packName: com.android.systemui receiver:android.os.BinderProxy@c2cac28 timeout:5000 mCurrentMonitor: com.android.systemui"
    private val miuiSuccess = "10-16 23:54:39.680  2514  2514 D miui_face: face unlock success and keyguard dismiss"
    private val miuiNotAScan = "10-16 23:54:37.893  2514  2514 E miui_face: start face unlock fail, mKeyguardShowing =false;isDeviceInteractive =false;isSwitchingUser =false;isKeyguardGoingAway =false"


    private val appFingerprintMatched = "10-17 15:53:32.388  2007  3690 V Biometrics/AuthenticationClient: onAuthenticated(true), ID:744165582, Owner: com.android.settings, isBP: true, listener: com.android.server.biometrics.sensors.ClientMonitorCallbackConverter@a1bdb1f, requireConfirmation: false, user: 0, clientMonitor: {[2243] com.android.server.biometrics.sensors.fingerprint.aidl.FingerprintAuthenticationClient, proto=3, owner=com.android.settings, cookie=1467723854, requestId=65, userId=0}"


    private val miuiKeyguardFingerprint = "10-17 13:56:20.741  2514  2514 W miui_keyguard: unlock keyguard by fp"

}

class MiuiAppLockLogTest {


    private val appScan = "D/miui.face.FaceService( 3929): authenticate, packName: com.miui.securitycenter receiver:android.os.BinderProxy@b0a901b timeout:5000 mCurrentMonitor: null"
    private val keyguardScan = "D/miui.face.FaceService( 3929): authenticate, packName: com.android.systemui receiver:android.os.BinderProxy@c2cac28 timeout:5000 mCurrentMonitor: com.android.systemui"
    private val prompt = "D/KeyguardEditorHelper( 2514): onTopActivityMayChanged, topActivity=ComponentInfo{com.miui.securitycenter/com.miui.applicationlock.ConfirmAccessControl}; mState=IDEL"
    private val otherTop = "D/KeyguardEditorHelper( 2514): onTopActivityMayChanged, topActivity=ComponentInfo{com.miui.gallery/com.miui.gallery.activity.HomePageActivity}; mState=IDEL"
    private val faceMatch = "D/ConfirmAccessControl(13282): onFaceAuthenticated"
    private val faceHelp = "I/ConfirmAccessControl(13282):  onFaceHelp tip:Couldn't recognize youhelpCode = 0"
    private val token = "D/Biometrics/AuthenticationClient( 1786): addAuthToken: 0"
    private val appFingerprintDone = "D/BiometricScheduler/Fingerprint21( 1786): [Finishing] {[1403] com.android.server.biometrics.sensors.fingerprint.hidl.FingerprintAuthenticationClient, proto=3, owner=com.miui.securitycenter, cookie=0, requestId=608, userId=0}, success: true"
    private val appFingerprintCancelled = appFingerprintDone.replace("success: true", "success: false")
    private val keyguardFingerprintDone = appFingerprintDone.replace("com.miui.securitycenter", "com.android.systemui")












}
