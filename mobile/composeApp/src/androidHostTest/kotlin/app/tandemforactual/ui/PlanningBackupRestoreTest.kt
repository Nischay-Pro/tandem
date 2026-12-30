package app.tandemforactual.ui

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.planning.AccountCurrency
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.MoveMarks
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.data.planning.UnpackedDatabase
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.fileSize
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.HELD_BACKUP_LOCKED_LIMIT_MILLIS
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.PlanningBackupSource
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planningBackupJson
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.BackupFlow
import app.tandemforactual.ui.feature.export.ExportRange
import app.tandemforactual.ui.feature.export.RestoreTarget
import app.tandemforactual.ui.feature.export.describeBackup
import app.tandemforactual.ui.feature.export.exportFileName
import app.tandemforactual.ui.feature.export.exportRangeDates
import app.tandemforactual.ui.feature.export.restoredName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_check_from_named
import app.tandemforactual.ui.generated.resources.backup_check_nothing
import app.tandemforactual.ui.generated.resources.backup_default_budget_name
import app.tandemforactual.ui.generated.resources.backup_nothing_restored
import app.tandemforactual.ui.generated.resources.backup_restore_extras_message
import app.tandemforactual.ui.generated.resources.backup_restore_failed
import app.tandemforactual.ui.generated.resources.backup_restore_new_message
import app.tandemforactual.ui.generated.resources.backup_restore_password_incorrect
import app.tandemforactual.ui.generated.resources.backup_restore_password_required
import app.tandemforactual.ui.generated.resources.backup_restore_sign_in
import app.tandemforactual.ui.generated.resources.backup_restore_unreadable
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import app.tandemforactual.ui.generated.resources.backup_restored_name
import app.tandemforactual.ui.generated.resources.backup_restored_without_extras
import app.tandemforactual.ui.generated.resources.backup_size_kb
import app.tandemforactual.ui.generated.resources.backup_size_mb
import app.tandemforactual.ui.generated.resources.backup_wrong_passphrase
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningBackupRestoreTest {
    private val home =
        AppState().apply {
            selectedBudgetId = "b1"
            selectedBudget = "Home"
        }

    private fun flow(
        session: TandemMobileSession,
        scope: CoroutineScope,
        reports: MutableList<Pair<UiText, InlineMessageKind>>,
        uploads: Boolean = false,
        unpack: suspend (OpenedBackup.Contents, String?, (String) -> Unit) -> UnpackedDatabase = { backup, passphrase, made ->
            BackupArchive
                .unpackDatabase(checkNotNull(backup.backupPath), passphrase, BackupIntake.temporaryDirectory, backup.databaseSize)
                .also { if (it is UnpackedDatabase.Ready) made(it.path) }
        },
        held: HeldBackup = session.pickedBackup,
        restoreBudget: suspend (
            OpenedBackup.Contents,
            String,
            String,
            String?,
        ) -> RestoredBudget = { _, _, _, _ -> error("Not restoring a budget") },
    ) = BackupFlow(
        home,
        session,
        scope,
        BackupEncryption(
            BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore()),
            false,
        ),
        { _, _, _ -> },
        {
            reports += it
        },
        lasting = scope,
        restoreBudget = { backup, database, name, password, onUpload ->
            if (uploads) onUpload()
            restoreBudget(backup, database, name, password)
        },
        unpackDatabase = unpack,
        held = held,
    )

    /** A pick of [bytes], which the file picker would have copied to a file. */
    private fun BackupFlow.onPicked(bytes: ByteArray?) =
        onPicked(
            if (bytes == null) {
                PickedBackup.Unreadable
            } else {
                PickedBackup.Copied(createTempFile(suffix = ".backup").toFile().apply { writeBytes(bytes) }.path)
            },
        )

    @Test
    fun aPickThatFinishesWhileAnotherBackupIsOpeningIsDeletedAndACancelledCopyIsIgnored(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports)
                val copying = CopyingBackup(10L shl 20)
                flow.copying = copying
                flow.onPicked(PickedBackup.Cancelled)
                assertSame(copying, flow.copying)
                assertTrue(reports.isEmpty())
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, "correct horse"))
                assertTrue(flow.opening)
                val second = createTempFile(suffix = ".backup").toFile().apply { writeBytes(byteArrayOf(1)) }
                flow.copying = CopyingBackup(null)
                flow.onPicked(PickedBackup.Copied(second.path))
                assertFalse(second.exists())
                assertNull(flow.copying)
                flow.settle()
                assertTrue(flow.askingPassphrase)
            }
        }

    @Test
    fun aPickedBackupStaysThroughTheAppLockAndIsGoneWhenLeftOrLockedTooLong(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            var now = 0L
            val held = HeldBackup { now }
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            val plain = BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, null)
            coroutineScope {
                val flow = flow(session, this, reports, held = held)
                flow.onPicked(plain)
                flow.settle()
                val file = File(assertNotNull(held.path))
                assertNotNull(flow.pendingRestore)

                held.lockChanged(true)
                now += HELD_BACKUP_LOCKED_LIMIT_MILLIS - 1
                held.lockChanged(false)
                assertTrue(file.exists())
                val back = flow(session, this, reports, held = held)
                back.resume()
                back.settle()
                assertNotNull(back.pendingRestore)

                held.lockChanged(true)
                assertFalse(held.expireIfStale())
                now += HELD_BACKUP_LOCKED_LIMIT_MILLIS
                held.lockChanged(false)
                assertFalse(file.exists())
                assertNull(held.path)

                flow.onPicked(plain)
                flow.settle()
                val left = File(assertNotNull(held.path))
                held.forget()
                assertFalse(left.exists())
                held.lockChanged(true)
                assertFalse(held.expireIfStale())
            }
        }

    @Test
    fun aSealedBackupKeptThroughTheLockAsksForItsPassphraseAgainAndSaysWhy(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            val held = HeldBackup { 0L }
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            coroutineScope {
                val flow = flow(session, this, reports, held = held)
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, "correct horse"))
                flow.settle()
                flow.submit("correct horse")
                flow.settle()
                assertEquals("correct horse", held.passphrase)
                held.lockChanged(true)
                assertNull(held.passphrase)
                held.lockChanged(false)
                val back = flow(session, this, reports, held = held)
                assertFalse(back.passphraseAgain)
                back.resume()
                back.settle()
                assertTrue(back.askingPassphrase && back.passphraseAgain)
                back.dismiss()
                assertFalse(back.passphraseAgain)
                assertNull(held.path)
            }
        }

    @Test
    fun signingOutDeletesAHeldBackup(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            val file = createTempFile(suffix = ".backup").toFile().apply { writeBytes(byteArrayOf(1)) }
            session.pickedBackup.path = file.path

            assertTrue(session.signOutAndClearLocalData())

            assertNull(session.pickedBackup.path)
            assertFalse(file.exists())
        }

    @Test
    fun aSmallKnownCopyIsNotWorthShowingUntilItIsSlow() {
        assertFalse(CopyingBackup(1L shl 20).worthShowing(0L))
        assertTrue(CopyingBackup(1L shl 20).worthShowing(CopyingBackup.SHOWN_AFTER_MILLIS))
        assertTrue(CopyingBackup(null).worthShowing(0L))
        assertTrue(CopyingBackup(CopyingBackup.SHOWN_FROM_BYTES).worthShowing(0L))
    }

    private suspend fun BackupFlow.settle() {
        while (restoring || opening) delay(5)
    }

    private val extras =
        """{"format":"tandem-planning-backup","version":1,"budgetId":"b1","budgetName":"Home","createdOn":"2026-11-20",""" +
            """"records":[{"id":"g1","type":"planning.savings_goal","body":{}}]}"""

    @Test
    fun anEncryptedBackupOpensWithItsPassphraseAndSaysWhatItHolds(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports)
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", extras, "correct horse"))
                flow.settle()
                assertTrue(flow.askingPassphrase)
                flow.submit("wrong horse")
                flow.settle()
                assertEquals(uiText(Res.string.backup_wrong_passphrase), flow.error)
                flow.submit("correct horse")
                flow.settle()
                assertFalse(flow.askingPassphrase)
                val pending = assertNotNull(flow.pendingRestore)
                assertTrue(flow.openedWithPassphrase)
                assertEquals(RestoreTarget.NEW_BUDGET, flow.restoreTarget)
                assertEquals(
                    uiText(Res.string.backup_restore_new_message, uiText(Res.string.backup_restored_name, "Home"), "Home"),
                    flow.restoreMessage(pending),
                )
                flow.restoreTarget = RestoreTarget.EXTRAS_ONLY
                assertEquals(uiText(Res.string.backup_restore_extras_message, "Home"), flow.restoreMessage(pending))
                flow.cancelRestore()
                assertNull(flow.pendingRestore)
            }
            assertTrue(reports.isEmpty())
        }

    @Test
    fun closingThePassphraseDialogWhileItOpensLetsGoOfTheFile(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports)
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", extras, "correct horse"))
                flow.settle()
                flow.submit("correct horse")
                assertTrue(flow.opening)
                flow.dismiss()
                flow.settle()
                assertNull(flow.pendingRestore)
                flow.submit("correct horse")
                assertFalse(flow.opening)
            }
            assertTrue(reports.isEmpty())
        }

    @Test
    fun aBudgetOnlyBackupOffersANewBudgetAndAFileWithNothingToRestoreSaysSo(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports)
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, null))
                flow.settle()
                assertEquals(RestoreTarget.NEW_BUDGET, flow.restoreTarget)
                assertFalse(flow.openedWithPassphrase)
                assertEquals(
                    uiText(Res.string.backup_restored_name, uiText(Res.string.backup_default_budget_name)),
                    restoredName(assertNotNull(flow.pendingRestore)),
                )
                flow.cancelRestore()
                flow.onPicked("""{"format":"tandem-planning-backup","version":1,"records":[]}""".encodeToByteArray())
                flow.settle()
                assertNull(flow.pendingRestore)
                flow.onPicked("not a backup".encodeToByteArray())
                flow.settle()
                flow.onPicked(null)
                flow.settle()
            }
            assertEquals(listOf(InlineMessageKind.INFO, InlineMessageKind.ERROR, InlineMessageKind.ERROR), reports.map { it.second })
            assertEquals(uiText(Res.string.backup_check_nothing), (reports.first().first as UiText.Resource).args.first())
        }

    @Test
    fun restoringAsANewBudgetUploadsItBringsTheExtrasAlongAndOpensIt(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val uploads = mutableListOf<Pair<String, String?>>()
                val opened = mutableListOf<BudgetCatalogItem>()
                var databaseFile: File? = null
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val flow =
                    flow(session, this, reports) { _, unpacked, name, password ->
                        databaseFile = File(unpacked)
                        assertTrue(File(unpacked).readBytes().contentEquals(TEST_DATABASE))
                        uploads += name to password
                        RestoredBudget("b9", name, encrypted = false)
                    }
                flow.openBudget = { opened += it }
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", extras, null))
                flow.settle()
                assertTrue(uploads.isEmpty())
                flow.confirmRestore()
                flow.settle()

                assertEquals(listOf<Pair<String, String?>>("Home (restored)" to null), uploads)
                assertEquals(listOf(BudgetCatalogItem("b9", "Home (restored)", false)), opened)
                val notice = session.transactions.undoNotices.single()
                assertEquals(
                    uiText(Res.string.backup_restored_as_new, "Home (restored)") to InlineMessageKind.SUCCESS,
                    notice.message to notice.kind,
                )
                assertTrue(reports.isEmpty())
                assertEquals(listOf("g1"), session.planning.backupRecords("b9")?.map { it.first })
                assertTrue(session.planning.backupRecords("b1").isNullOrEmpty())
                assertNull(flow.pendingRestore)
                assertFalse(databaseFile!!.exists())
            } finally {
                database.close()
            }
        }

    @Test
    fun aBudgetRestoredAsNewTakesTheNameTheUserTypedAndFallsBackWhenItIsBlank(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val uploads = mutableListOf<String>()
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val flow =
                    flow(session, this, reports) { _, _, name, _ ->
                        uploads += name
                        RestoredBudget("b9", name, encrypted = false)
                    }
                flow.openBudget = {}
                repeat(2) { round ->
                    flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", extras, null))
                    flow.settle()
                    assertNull(flow.restoreName)
                    flow.restoreName = if (round == 0) "  Family budget  " else "   "
                    val shownWhileNamesAreHidden = flow.restoreMessage(checkNotNull(flow.pendingRestore)).load(maskNames = true)
                    assertFalse(MASKED_NAME in shownWhileNamesAreHidden, shownWhileNamesAreHidden)
                    flow.confirmRestore()
                    flow.settle()
                }

                assertEquals(listOf("Family budget", "Home (restored)"), uploads)
            } finally {
                database.close()
            }
        }

    @Test
    fun anEncryptedBudgetAsksForItsPasswordAndAFailedRestoreChangesNothing(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            val opened = mutableListOf<BudgetCatalogItem>()
            val flow =
                flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports) { _, _, name, password ->
                    when (password) {
                        null -> throw TandemApiException("budget_password_required")
                        "nope" -> throw TandemApiException("budget_password_incorrect")
                        "offline" -> throw IllegalStateException("unreachable")
                        "expired" -> throw TandemApiException("sign_in_expired")
                        "newer" -> throw TandemApiException("budget_key_unsupported")
                        "damaged" -> throw TandemApiException("backup_unreadable")
                        else -> RestoredBudget("b9", name, encrypted = true)
                    }
                }
            flow.openBudget = { opened += it }
            flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1","budgetName":"Locked"}""", null, null))
            flow.settle()
            flow.confirmRestore()
            flow.settle()
            assertTrue(flow.needsBudgetPassword)
            assertEquals(uiText(Res.string.backup_restore_password_required), flow.restoreError)
            val failures =
                listOf("nope", "offline", "expired", "newer", "damaged").map {
                    flow.confirmRestore(it)
                    flow.settle()
                    flow.restoreError
                }
            assertEquals(
                listOf(
                    uiText(Res.string.backup_restore_password_incorrect),
                    uiText(Res.string.backup_restore_failed),
                    uiText(Res.string.backup_restore_sign_in),
                    uiText(Res.string.session_api_budget_key_unsupported),
                    uiText(Res.string.backup_restore_unreadable),
                ),
                failures,
            )
            assertNotNull(flow.pendingRestore)
            assertTrue(opened.isEmpty() && reports.isEmpty())

            flow.confirmRestore("secret")
            flow.settle()
            assertEquals(listOf(BudgetCatalogItem("b9", "Locked (restored)", true)), opened)
            assertFalse(flow.needsBudgetPassword)
            assertNull(flow.pendingRestore)
            flow.confirmRestore()
        }

    @Test
    fun aRestoreCanBeCancelledOnlyUntilItUploads(): Unit =
        runBlocking {
            for (uploads in listOf(false, true)) {
                val wait = CompletableDeferred<RestoredBudget>()
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                val session = TandemMobileSession(TandemApiClient(), null, { 100L })
                val flow = flow(session, this, reports, uploads) { _, _, _, _ -> wait.await() }
                flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, null))
                flow.settle()
                flow.confirmRestore("secret")
                while (uploads && !flow.uploading) delay(5)

                flow.cancelRestore()

                assertEquals(uploads, flow.pendingRestore != null)
                wait.complete(RestoredBudget("b9", "Home", encrypted = true))
                flow.settle()
                assertEquals(if (uploads) 1 else 0, session.transactions.undoNotices.size)
                assertFalse(flow.uploading)
            }
        }

    @Test
    fun aRestoreCancelledWhileTheDatabaseIsBeingUnpackedLeavesNoFile(): Unit =
        runBlocking {
            val file = createTempFile(suffix = ".sqlite").toFile().apply { writeText("database") }
            val gate = CompletableDeferred<Unit>()
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            val unpack: suspend (OpenedBackup.Contents, String?, (String) -> Unit) -> UnpackedDatabase = { _, _, made ->
                made(file.path)
                gate.await()
                UnpackedDatabase.Ready(file.path)
            }
            val flow = flow(session, this, mutableListOf(), unpack = unpack)
            flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", null, null))
            flow.settle()
            flow.confirmRestore()
            assertTrue(flow.restoring)

            flow.cancelRestore()
            flow.settle()

            assertFalse(file.exists())
        }

    @Test
    fun aBudgetRestoredWithoutItsExtrasSaysTheBudgetWasStillCreated(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            val opened = mutableListOf<BudgetCatalogItem>()
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            val flow =
                flow(session, this, reports) { _, _, name, _ ->
                    RestoredBudget("b9", name, encrypted = false)
                }
            flow.openBudget = { opened += it }
            flow.onPicked(BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", extras, null))
            flow.settle()
            flow.confirmRestore()
            flow.settle()
            assertNull(flow.restoreError)
            assertNull(flow.pendingRestore)
            assertEquals(listOf(BudgetCatalogItem("b9", "Home (restored)", false)), opened)
            val (message, kind) =
                session.transactions.undoNotices
                    .single()
                    .run { message to kind }
            assertEquals(InlineMessageKind.WARNING, kind)
            assertEquals(uiText(Res.string.backup_restored_without_extras, "Home (restored)"), message)
        }

    @Test
    fun restoringOnlyHappensAfterConfirmingAndNothingRestoredIsAnError(): Unit =
        runBlocking {
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, reports)
                flow.onPicked(extras.encodeToByteArray())
                flow.settle()
                assertNotNull(flow.pendingRestore)
                assertTrue(reports.isEmpty())
                flow.confirmRestore()
            }
            assertEquals(listOf(InlineMessageKind.ERROR), reports.map { it.second })
        }

    @Test
    fun extrasThatCannotBeWrittenReportNothingRestoredInsteadOfCrashing(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            database.close()
            val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), database, { 100L }), this, reports)
                flow.onPicked(extras.encodeToByteArray())
                flow.settle()
                flow.confirmRestore()
            }
            assertEquals(listOf(uiText(Res.string.backup_nothing_restored) to InlineMessageKind.ERROR), reports)
        }

    @Test
    fun extrasKeepCurrenciesRatesAndResidencePeriodsThroughARestore(): Unit =
        runBlocking {
            val source = newPlanningTestDatabase()
            val target = newPlanningTestDatabase()
            try {
                val period =
                    JurisdictionPeriod("period-1", PeriodKind.RESIDENCE, Region.CA, "2024-01", marks = MoveMarks(created = "move-1"))
                val first = TandemMobileSession(TandemApiClient(), source, { 100L })
                first.planning.saveAccountCurrency("b1", "acct-1", "EUR")
                first.planning.saveExchangeRate("b1", ExchangeRate("EUR", "USD", "1.08", "2026-11-01"))
                first.planning.saveJurisdictionPeriods("b1", listOf(period))
                val json = planningBackupJson(first.planning.backupRecords("b1")!!, PlanningBackupSource("b1", "Home", "2026-11-20"))
                val file = BudgetBackupFile.build(TEST_DATABASE, """{"id":"b1"}""", json, null)

                val second = TandemMobileSession(TandemApiClient(), target, { 100L })
                val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
                coroutineScope {
                    val flow = flow(second, this, reports)
                    flow.onPicked(file)
                    flow.settle()
                    flow.restoreTarget = RestoreTarget.EXTRAS_ONLY
                    flow.confirmRestore()
                    home.selectedBudgetId = "b2"
                }

                assertEquals(InlineMessageKind.SUCCESS, reports.single().second)
                assertEquals(pluralUiText(Res.plurals.backup_restored_extras, 3, "3"), reports.single().first)
                assertEquals(
                    listOf(AccountCurrency.TYPE, ExchangeRate.TYPE, JurisdictionPeriod.TYPE),
                    second.planning.backupRecords("b1")?.map { it.second },
                )
                assertEquals(
                    period.toJson(),
                    second.planning
                        .backupRecords("b1")
                        ?.last()
                        ?.third,
                )
                assertTrue(second.planning.backupRecords("b2").isNullOrEmpty())
            } finally {
                source.close()
                target.close()
            }
        }

    @Test
    fun aBackupFromAnotherBudgetNamesIt(): Unit =
        runBlocking {
            coroutineScope {
                val flow = flow(TandemMobileSession(TandemApiClient(), null, { 100L }), this, mutableListOf())
                flow.onPicked(extras.replace("\"b1\"", "\"b2\"").replace("\"Home\"", "\"Cabin\"").encodeToByteArray())
                flow.settle()
                val pending = assertNotNull(flow.pendingRestore)
                assertEquals(RestoreTarget.EXTRAS_ONLY, flow.restoreTarget)
                assertEquals(uiText(Res.string.backup_restored_name, "Cabin"), restoredName(pending))
                assertEquals(uiText(Res.string.backup_restore_extras_message, "Home"), flow.restoreMessage(pending))
                assertEquals(
                    uiText(Res.string.backup_check_from_named, "Cabin"),
                    (describeBackup(pending, "b1") as UiText.Resource).args.last(),
                )
            }
        }

    @Test
    fun fileSizesReadInKilobytesThenMegabytes() {
        assertEquals(uiText(Res.string.backup_size_kb, "1"), fileSize(10))
        assertEquals(uiText(Res.string.backup_size_kb, "348"), fileSize(356_352))
        assertEquals(uiText(Res.string.backup_size_mb, "2.5"), fileSize(2_621_440))
    }

    @Test
    fun thisMonthExportsTodaysMonth() {
        assertEquals("2026-11-01" to "2026-11-30", exportRangeDates(ExportRange.MONTH, "2026-11-26"))
        assertEquals("2025-01-01" to "2025-12-31", exportRangeDates(ExportRange.LAST_YEAR, "2026-11-26"))
        assertEquals("home-2026-11.csv", exportFileName("Home", ExportRange.MONTH, "2026-11-26"))
        assertEquals("budget-all.csv", exportFileName("", ExportRange.ALL, "2026-11-26"))
        assertEquals("budget-2026.csv", exportFileName("家計簿", ExportRange.YEAR, "2026-11-26"))
    }
}
