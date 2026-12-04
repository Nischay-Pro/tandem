package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.pendingCategoryCreatesFor
import app.tandemforactual.ui.core.session.waitForConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveBudgetModelsTest {
    @Test
    fun readsCarryoverFromTheRefreshedMonthSnapshot() {
        val monthJson =
            """{"categoryGroups":[{"id":"fashion","categories":[{"id":"accessories","carryover":true},{"id":"clothing","carryover":false}]}]}"""

        assertEquals(true, budgetMonthCategoryCarryover(monthJson, "accessories"))
        assertEquals(false, budgetMonthCategoryCarryover(monthJson, "clothing"))
        assertNull(budgetMonthCategoryCarryover(monthJson, "missing"))
        assertNull(budgetMonthCategoryCarryover("not json", "accessories"))
    }

    @Test
    fun mapsLiveAccountBalanceAndOffBudgetState() {
        val accounts =
            liveAccountSummaries(
                listOf(
                    record(
                        type = "account",
                        id = "checking",
                        name = "Checking",
                        json = """{"id":"checking","balance_current":12500,"type":"checking","offbudget":false}""",
                    ),
                    record(
                        type = "account",
                        id = "loan",
                        name = "Auto loan",
                        json = """{"id":"loan","balance_current":-80000,"type":"loan","offbudget":true}""",
                    ),
                ),
            )

        assertEquals(
            listOf(
                LiveAccountSummary("checking", "Checking", 12_500, AccountKind.BANK, false),
                LiveAccountSummary("loan", "Auto loan", -80_000, AccountKind.LOAN, true),
            ),
            accounts,
        )
    }

    @Test
    fun aCardNetworkShowsOnlyOnACreditCard() {
        val accounts =
            liveAccountSummaries(
                listOf(
                    record(type = "account", id = "card", name = "Rewards", json = """{"id":"card","type":"credit"}"""),
                    record(type = "account", id = "checking", name = "Checking", json = """{"id":"checking","type":"checking"}"""),
                ),
                cardNetworks = mapOf("card" to CardNetwork.VISA, "checking" to CardNetwork.AMEX),
            )

        assertEquals(CardNetwork.VISA, accounts.first { it.id == "card" }.cardNetwork)
        assertNull(accounts.first { it.id == "checking" }.cardNetwork)
    }

    @Test
    fun usesActualAccountGroupsTypesAndClosedState() {
        val accounts =
            liveAccountSummaries(
                listOf(
                    record(
                        type = "account",
                        id = "checking",
                        name = "Chase Checking",
                        json = """{"id":"checking","account_group_id":"daily","balance_current":12000}""",
                    ),
                    record(
                        type = "account",
                        id = "visa",
                        name = "Visa Signature",
                        json = """{"id":"visa","type":"credit","balance_current":-2000}""",
                    ),
                    record(
                        type = "account",
                        id = "loan",
                        name = "Auto loan",
                        json = """{"id":"loan","type":"mortgage","balance_current":-80000,"offbudget":true}""",
                    ),
                    record(
                        type = "account",
                        id = "brokerage",
                        name = "Brokerage investments",
                        json = """{"id":"brokerage","type":"investment","balance_current":30000,"offbudget":true}""",
                    ),
                    record(
                        type = "account",
                        id = "closed",
                        name = "Old Savings",
                        json = """{"id":"closed","closed":true,"balance_current":0}""",
                    ),
                ),
                listOf(record(type = "account-group", id = "daily", name = "Everyday")),
            )

        assertEquals("Everyday", accounts.first().accountGroupName)
        assertEquals("daily", accounts.first().accountGroupId)
        assertEquals(AccountKind.BANK, liveAccountGroup(accounts[0]))
        assertEquals(AccountKind.CREDIT_CARD, liveAccountGroup(accounts[1]))
        assertEquals(AccountKind.MORTGAGE, liveAccountGroup(accounts[2]))
        assertEquals(AccountKind.INVESTMENT, liveAccountGroup(accounts[3]))
        assertEquals(null, liveAccountGroup(accounts[4]))
        assertEquals(true, accounts[4].closed)
    }

    @Test
    fun groupsAccountsByActualTypeWithoutReadingNamesOrRepeatingBudgetScope() {
        val accounts =
            liveAccountSummaries(
                listOf(
                    record(
                        type = "account",
                        id = "elmira",
                        name = "Elmira Savings",
                        json = """{"id":"elmira","type":"checking","offbudget":false}""",
                    ),
                    record(
                        type = "account",
                        id = "credit-union",
                        name = "Credit Union Checking",
                        json = """{"id":"credit-union","type":"checking","offbudget":false}""",
                    ),
                    record(
                        type = "account",
                        id = "discard",
                        name = "Discard Fund",
                        json = """{"id":"discard","type":"savings","offbudget":false}""",
                    ),
                    record(
                        type = "account",
                        id = "debt-free",
                        name = "Debt-free Savings",
                        json = """{"id":"debt-free","type":"savings","offbudget":true}""",
                    ),
                ),
            )

        assertEquals(AccountKind.BANK, liveAccountGroup(accounts[0]))
        assertEquals(liveAccountGroup(accounts[0]), liveAccountGroup(accounts[1]))
        assertEquals(AccountKind.SAVINGS, liveAccountGroup(accounts[2]))
        assertEquals(liveAccountGroup(accounts[2]), liveAccountGroup(accounts[3]))
        assertFalse(accounts[2].offBudget)
        assertTrue(accounts[3].offBudget)
    }

    @Test
    fun aChosenKindWinsOverGuessesAndUnknownAccountsStayUnconfirmed() {
        val accounts =
            liveAccountSummaries(
                listOf(
                    record(type = "account", id = "card", name = "Credit card", json = """{"id":"card"}"""),
                    record(type = "account", id = "joint", name = "Joint", json = """{"id":"joint"}"""),
                    record(type = "account", id = "linked", name = "Joint", json = """{"id":"linked","official_name":"Platinum Visa"}"""),
                    record(type = "account", id = "cash", name = "Credit card", json = """{"id":"cash"}"""),
                ),
                accountKinds = mapOf("cash" to AccountKind.CASH),
            )

        assertEquals(
            listOf(AccountKind.CREDIT_CARD, AccountKind.OTHER, AccountKind.CREDIT_CARD, AccountKind.CASH),
            accounts.map { it.kind },
        )
        assertEquals(listOf(false, false, false, true), accounts.map { it.kindChosen })
        assertEquals(
            listOf(AccountKind.CREDIT_CARD, AccountKind.OTHER, AccountKind.CREDIT_CARD, AccountKind.CASH),
            accounts.map(::liveAccountGroup),
        )
    }

    @Test
    fun mapsVisibleBudgetGroupsAndCategoriesWithRecordNameFallbacks() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":5000,"forNextMonth":1200,"incomeAvailable":9000,"totalIncome":6500,"totalBudgeted":4000,"totalSpent":1800,"categoryGroups":[{"id":"essentials","categories":[{"id":"rent","budgeted":2500,"activity":-2500,"balance":0,"carryover":true},{"id":"hidden","budgeted":100,"activity":0,"hidden":true},{"id":"deleted","budgeted":100,"activity":0,"deleted":true}]},{"id":"hidden-group","hidden":true,"categories":[{"id":"ignored","budgeted":100}]}]}""",
            )
        val categories =
            listOf(
                record(type = "category", id = "rent", name = "Rent"),
                record(
                    type = "category",
                    id = "home-maintenance",
                    name = "Home Maintenance",
                    json = """{"id":"home-maintenance","group":"essentials"}""",
                ),
                record(type = "category", id = "hidden", name = "Hidden"),
                record(type = "category", id = "deleted", name = "Deleted"),
            )
        val groups = listOf(record(type = "category-group", id = "essentials", name = "Essentials"))

        val summary = liveBudgetMonthSummary(month, categories, groups)

        assertEquals(5_000, summary?.toBudgetMinor)
        assertEquals(9_000, summary?.incomeAvailableMinor)
        assertEquals(6_500, summary?.totalIncomeMinor)
        assertEquals(4_000, summary?.totalBudgetedMinor)
        assertEquals(1_800, summary?.totalSpentMinor)
        assertEquals(1_200, summary?.heldForNextMonthMinor)
        assertEquals(1, summary?.groups?.size)
        assertEquals("Essentials", summary?.groups?.single()?.name)
        assertEquals(
            listOf(
                LiveCategorySummary("rent", "Rent", 2_500, -2_500, 0, carryover = true),
                LiveCategorySummary("home-maintenance", "Home Maintenance", 0, 0, 0),
            ),
            summary?.groups?.single()?.categories,
        )
        assertNull(liveBudgetMonthSummary(null, categories, groups))
    }

    @Test
    fun trackingIncomeReadsReceivedAndItsPlanStaysOutOfBudgetedSpending() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":null,"totalBudgeted":2500,"totalSpent":-2000,"totalIncome":4500,""" +
                        """"categoryGroups":[{"id":"income","is_income":true,"categories":[{"id":"salary","budgeted":5000,""" +
                        """"received":4500,"balance":500}]},{"id":"home","is_income":false,"categories":[{"id":"rent",""" +
                        """"budgeted":2500,"spent":-2000,"balance":500}]}]}""",
            )
        val summary =
            requireNotNull(
                liveBudgetMonthSummary(
                    monthRecord = month,
                    categoryRecords = emptyList(),
                    categoryGroupRecords = emptyList(),
                    pendingBudgetMutations =
                        listOf(
                            queuedBudgetMutation(
                                BudgetReorderKind.SET_CATEGORY_AMOUNT,
                                itemId = "salary",
                                payload = """{"month":"2026-11","amountMinor":6000}""",
                            ),
                        ),
                ),
            )

        val salary =
            summary.groups
                .first { it.isIncome }
                .categories
                .single()
        assertEquals(6_000L, salary.assignedMinor)
        assertEquals(4_500L, salary.activityMinor)
        assertEquals(1_500L, salary.balanceMinor)
        assertEquals(2_500L, summary.totalBudgetedMinor)
        assertEquals(3_500L, trackingMonthFigures(summary.groups).plannedSavingsMinor)
    }

    @Test
    fun aPendingAmountGrowsAnEnvelopeTotalStoredAsANegativeNumber() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":6000,"totalBudgeted":-5000,"categoryGroups":[{"id":"home",""" +
                        """"categories":[{"id":"groceries","budgeted":1500,"activity":-800,"balance":700}]}]}""",
            )
        val raise =
            queuedBudgetMutation(
                BudgetReorderKind.SET_CATEGORY_AMOUNT,
                itemId = "groceries",
                payload = """{"month":"2026-11","amountMinor":2400}""",
            )

        val summary =
            liveBudgetMonthSummary(
                monthRecord = month,
                categoryRecords = listOf(record(type = "category", id = "groceries", name = "Groceries")),
                categoryGroupRecords = listOf(record(type = "category-group", id = "home", name = "Home")),
                pendingBudgetMutations = BudgetReorderQueueState().enqueue(raise).moves,
            )

        assertEquals(-5_900L, summary?.totalBudgetedMinor)
        assertEquals(5_100L, summary?.toBudgetMinor)
    }

    @Test
    fun aPendingAmountInAnEmptyMonthKeepsEachBudgetTypesSign() {
        fun summary(toBudget: String) =
            liveBudgetMonthSummary(
                monthRecord =
                    record(
                        type = "budget-month",
                        id = "2026-12",
                        json =
                            """{"month":"2026-12","toBudget":$toBudget,"totalBudgeted":0,"categoryGroups":[{"id":"home",""" +
                                """"categories":[{"id":"groceries","budgeted":0,"activity":0,"balance":0}]}]}""",
                    ),
                categoryRecords = listOf(record(type = "category", id = "groceries", name = "Groceries")),
                categoryGroupRecords = listOf(record(type = "category-group", id = "home", name = "Home")),
                pendingBudgetMutations =
                    BudgetReorderQueueState()
                        .enqueue(
                            queuedBudgetMutation(
                                BudgetReorderKind.SET_CATEGORY_AMOUNT,
                                itemId = "groceries",
                                payload = """{"month":"2026-12","amountMinor":100}""",
                            ),
                        ).moves,
            )

        assertEquals(-100L, summary("500")?.totalBudgetedMinor)
        assertEquals(100L, summary("null")?.totalBudgetedMinor)
    }

    @Test
    fun projectsQueuedOfflineBudgetChangesAndClearsPendingMarksAfterSync() {
        val originalMonth =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":6000,"forNextMonth":0,"totalBudgeted":-5000,"categoryGroups":[{"id":"home","categories":[{"id":"rent","budgeted":2500,"activity":-2000,"balance":500,"carryover":true},{"id":"groceries","budgeted":1500,"activity":-800,"balance":700,"carryover":false},{"id":"dining","budgeted":1000,"activity":-700,"balance":300,"carryover":false}]}]}""",
            )
        val categories =
            listOf(
                record(type = "category", id = "rent", name = "Rent"),
                record(type = "category", id = "groceries", name = "Groceries"),
                record(type = "category", id = "dining", name = "Dining"),
            )
        val groups = listOf(record(type = "category-group", id = "home", name = "Home"))
        val queuedMoves =
            listOf(
                queuedBudgetMutation(
                    BudgetReorderKind.SET_CATEGORY_AMOUNT,
                    itemId = "groceries",
                    payload = """{"month":"2026-11","amountMinor":2400}""",
                ),
                queuedBudgetMutation(
                    BudgetReorderKind.SET_CATEGORY_CARRYOVER,
                    itemId = "dining",
                    payload = """{"month":"2026-11","enabled":true}""",
                ),
                queuedBudgetMutation(
                    BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
                    itemId = "2026-11",
                    payload = """{"month":"2026-11","amountMinor":1200}""",
                ),
                queuedBudgetMutation(
                    BudgetReorderKind.MOVE_BUDGET_MONEY,
                    itemId = "groceries:dining",
                    payload =
                        """{"month":"2026-11","fromCategoryId":"groceries","toCategoryId":"dining","amountMinor":300}""",
                ),
            )
        val offlineQueue =
            queuedMoves.fold(BudgetReorderQueueState()) { queue, move ->
                queue.enqueue(move)
            }
        val waitingQueue = offlineQueue.waitForConnection(queuedMoves.first(), "Tandem is unavailable".asUiText())

        val optimistic =
            liveBudgetMonthSummary(
                monthRecord = originalMonth,
                categoryRecords = categories,
                categoryGroupRecords = groups,
                pendingBudgetMutations = waitingQueue.moves,
            )
        val projected = requireNotNull(optimistic)

        assertTrue(waitingQueue.waitingForConnection)
        assertEquals(3_900L, projected.toBudgetMinor)
        assertEquals(-5_900L, projected.totalBudgetedMinor)
        assertEquals(1_200L, projected.heldForNextMonthMinor)
        assertTrue(projected.heldForNextMonthPending)
        val projectedCategories =
            projected.groups
                .single()
                .categories
                .associateBy { it.id }
        assertEquals(2_100L, projectedCategories["groceries"]?.assignedMinor)
        assertEquals(1_300L, projectedCategories["groceries"]?.balanceMinor)
        assertEquals(1_300L, projectedCategories["dining"]?.assignedMinor)
        assertEquals(600L, projectedCategories["dining"]?.balanceMinor)
        assertTrue(projectedCategories["groceries"]?.pendingChanges == true)
        assertTrue(projectedCategories["dining"]?.pendingChanges == true)
        assertFalse(projectedCategories["rent"]?.pendingChanges == true)
        assertTrue(projectedCategories["dining"]?.carryover == true)

        val syncedMonth =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":3900,"forNextMonth":1200,"totalBudgeted":-5900,"categoryGroups":[{"id":"home","categories":[{"id":"rent","budgeted":2500,"activity":-2000,"balance":500,"carryover":true},{"id":"groceries","budgeted":2100,"activity":-800,"balance":1300,"carryover":false},{"id":"dining","budgeted":1300,"activity":-700,"balance":600,"carryover":true}]}]}""",
            )
        val afterSync = liveBudgetMonthSummary(syncedMonth, categories, groups)
        val synced = requireNotNull(afterSync)

        assertEquals(projected.toBudgetMinor, synced.toBudgetMinor)
        assertEquals(projected.heldForNextMonthMinor, synced.heldForNextMonthMinor)
        assertFalse(synced.heldForNextMonthPending)
        val projectedCategoryList =
            projected.groups
                .single()
                .categories
                .map { it.copy(pendingChanges = false) }
        val syncedCategoryList = synced.groups.single().categories
        assertEquals(
            projectedCategoryList,
            syncedCategoryList,
        )
    }

    @Test
    fun queuedHoldsAddToWhatIsAlreadyHeld() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json = """{"month":"2026-11","toBudget":6000,"forNextMonth":500,"totalBudgeted":0,"categoryGroups":[]}""",
            )
        val holds =
            listOf(700L, 300L).map {
                queuedBudgetMutation(
                    BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
                    itemId = "2026-11",
                    payload = """{"month":"2026-11","amountMinor":$it}""",
                )
            }
        val projected = requireNotNull(liveBudgetMonthSummary(month, emptyList(), emptyList(), pendingBudgetMutations = holds))
        assertEquals(1_500L, projected.heldForNextMonthMinor)
        assertEquals(5_000L, projected.toBudgetMinor)
    }

    @Test
    fun appliesPendingAssignmentsToCategoriesCreatedOffline() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json =
                    """{"month":"2026-11","toBudget":6000,"totalBudgeted":-5000,"categoryGroups":[{"id":"home","categories":[{"id":"rent","budgeted":5000,"activity":0,"balance":5000}]}]}""",
            )
        val categoryId = "local-category-1"
        val create =
            QueuedBudgetReorder(
                budgetId = "budget",
                scopeId = "home",
                kind = BudgetReorderKind.CREATE_CATEGORY,
                itemId = categoryId,
                targetId = null,
                desiredOrder = listOf(categoryId),
                encryptionPassword = null,
                name = "Savings",
                parentGroupId = "home",
            )
        val assignment =
            queuedBudgetMutation(
                BudgetReorderKind.SET_CATEGORY_AMOUNT,
                itemId = categoryId,
                payload = """{"month":"2026-11","amountMinor":2400}""",
            )
        val queue = BudgetReorderQueueState().enqueue(create).enqueue(assignment)

        val projected =
            requireNotNull(
                liveBudgetMonthSummary(
                    monthRecord = month,
                    categoryRecords = emptyList(),
                    categoryGroupRecords = listOf(record(type = "category-group", id = "home", name = "Home")),
                    pendingCategories = queue.pendingCategoryCreatesFor("budget"),
                    categoryBudgetOverrides = mapOf(categoryId to 2_400L),
                    pendingBudgetMutations = queue.moves,
                ),
            )

        assertEquals(3_600L, projected.toBudgetMinor)
        assertEquals(-7_400L, projected.totalBudgetedMinor)
        val budgetGroup = projected.groups.single()
        val savings = budgetGroup.categories.single { it.id == categoryId }
        assertEquals(2_400L, savings.assignedMinor)
        assertEquals(2_400L, savings.balanceMinor)
    }

    @Test
    fun hidesQueuedCategoryCreateWhenItHasAlsoBeenQueuedForDeletion() {
        val month =
            record(
                type = "budget-month",
                id = "2026-11",
                json = """{"month":"2026-11","categoryGroups":[{"id":"home","categories":[]}]}""",
            )
        val pendingCategoryId = "local-category-1"
        val queue =
            BudgetReorderQueueState()
                .enqueue(
                    QueuedBudgetReorder(
                        budgetId = "budget",
                        scopeId = "home",
                        kind = BudgetReorderKind.CREATE_CATEGORY,
                        itemId = pendingCategoryId,
                        targetId = null,
                        desiredOrder = listOf(pendingCategoryId),
                        encryptionPassword = null,
                        name = "Offline test",
                        parentGroupId = "home",
                    ),
                ).enqueue(
                    QueuedBudgetReorder(
                        budgetId = "budget",
                        scopeId = "category-$pendingCategoryId",
                        kind = BudgetReorderKind.DELETE_CATEGORY,
                        itemId = pendingCategoryId,
                        targetId = null,
                        desiredOrder = emptyList(),
                        encryptionPassword = null,
                    ),
                )

        val summary =
            liveBudgetMonthSummary(
                monthRecord = month,
                categoryRecords = emptyList(),
                categoryGroupRecords = listOf(record(type = "category-group", id = "home", name = "Home")),
                deletedCategoryIds = queue.deletedCategoryIdsFor("budget"),
                pendingCategories = queue.pendingCategoryCreatesFor("budget"),
            )

        assertEquals(emptyList(), summary?.groups?.single()?.categories)
    }

    @Test
    fun prefersLocalRecordJsonAndIgnoresInvalidBodies() {
        val local =
            record(
                type = "account",
                id = "checking",
                json = """{"id":"checking","balance_current":100}""",
            ).copy(localJson = """{"id":"checking","balance_current":250}""")
        val invalid = record(type = "account", id = "invalid", json = "[]")

        assertEquals(250, local.recordBody()?.longValue("balance_current"))
        assertNull(invalid.recordBody())
    }

    @Test
    fun mapsUpcomingSchedulesAndOmitsCompletedOrUndatedRows() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "rent",
                    json =
                        """
                        {"id":"rent","name":"Rent","payee":"landlord","account":"checking",
                         "amount":150000,"next_date":"2026-11-15","completed":false,
                         "date":{"frequency":"monthly","start":"2026-11-15"}}
                        """.trimIndent(),
                ),
                record(
                    type = "schedule",
                    id = "variable",
                    json =
                        """
                        {"id":"variable","payee":"utility","account":"checking",
                         "amount":{"num1":5000,"num2":12000},"next_date":"2026-11-18",
                         "date":"2026-11-18"}
                        """.trimIndent(),
                ),
                record(
                    type = "schedule",
                    id = "completed",
                    json = """{"id":"completed","next_date":"2026-11-01","completed":true}""",
                ),
                record(type = "schedule", id = "undated", json = """{"id":"undated"}"""),
            )

        val upcoming =
            liveScheduleSummaries(
                schedules,
                listOf(
                    record(type = "payee", id = "landlord", name = "North Apartments"),
                    record(type = "payee", id = "utility", name = "Electric Company"),
                ),
                listOf(record(type = "account", id = "checking", name = "Household Checking")),
                unnamed = UNNAMED_SCHEDULE,
            )

        assertEquals(listOf("rent", "variable"), upcoming.map { it.id })
        assertEquals("Rent", upcoming.first().name)
        assertEquals("Household Checking", upcoming.first().accountName)
        assertEquals(150_000, upcoming.first().amountMinor)
        assertEquals(5_000L to 12_000L, upcoming.last().amountRangeMinor)
        assertTrue(upcoming.first().canSkip)
        assertFalse(upcoming.last().canSkip)
    }

    @Test
    fun appliesQueuedScheduleEditsAndDeletesToTheLocalUpcomingList() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "rent",
                    json =
                        """{"id":"rent","name":"Rent","payee":"landlord","account":"checking","amount":150000,"next_date":"2026-11-15","date":{"frequency":"monthly","start":"2026-11-15"}}""",
                ),
                record(
                    type = "schedule",
                    id = "utility",
                    json =
                        """{"id":"utility","name":"Power","payee":"utility","account":"checking","amount":5000,"next_date":"2026-11-18","date":{"frequency":"monthly","start":"2026-11-18"}}""",
                ),
            )
        val queuedActions =
            listOf(
                scheduleAction(
                    id = "edit-rent",
                    recordId = "rent",
                    action = "edit",
                    patchJson =
                        """{"fields":{"name":"New Rent","accountId":"checking","payeeId":"landlord","amountMinor":165000,"amountOp":"is","date":{"frequency":"monthly","start":"2026-11-20"}}}""",
                ),
                scheduleAction(id = "delete-utility", recordId = "utility", action = "delete", patchJson = "{}"),
            )

        val upcoming =
            liveScheduleSummaries(
                schedules,
                listOf(record(type = "payee", id = "landlord", name = "North Apartments")),
                listOf(record(type = "account", id = "checking", name = "Household Checking")),
                queuedActions,
                UNNAMED_SCHEDULE,
            )

        assertEquals(listOf("rent"), upcoming.map { it.id })
        assertEquals("New Rent", upcoming.single().name)
        assertEquals("2026-11-20", upcoming.single().nextDate)
        assertEquals(165_000L, upcoming.single().amountMinor)
    }

    @Test
    fun theRegisterShowsMissedDueAndComingScheduledTransactions() {
        fun schedule(
            id: String,
            next: String,
            date: String,
            account: String = "checking",
        ) = LiveScheduleSummary(id, id, next, date, account, null, null, -1_000, null, "is", true)
        val schedules =
            listOf(
                schedule("rent", "2026-11-18", """{"frequency":"monthly","start":"2026-08-18"}"""),
                schedule("gym", "2026-11-21", """{"frequency":"weekly","start":"2026-11-07"}"""),
                schedule("paid", "2026-11-22", "\"2026-11-22\""),
                schedule("far", "2026-12-20", "\"2026-12-20\""),
                schedule("other", "2026-11-21", "\"2026-11-21\"", account = "savings"),
            )
        val transactions = listOf(record(type = "transaction", id = "t1", json = """{"id":"t1","schedule":"paid","date":"2026-11-20"}"""))

        val shown = scheduledOccurrences(schedules, transactions, "checking", "2026-11-21")

        assertEquals(
            listOf(
                Triple("rent", "2026-11-18", OccurrenceStatus.MISSED),
                Triple("gym", "2026-11-21", OccurrenceStatus.DUE),
                Triple("gym", "2026-11-28", OccurrenceStatus.UPCOMING),
            ),
            shown.map { Triple(it.schedule.id, it.date, it.status) },
        )
        assertTrue(scheduledOccurrences(schedules, transactions, "checking", "soon").isEmpty())
    }

    @Test
    fun aScheduleToATransferPayeeKnowsTheAccountItMovesMoneyTo() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "save",
                    json = """{"id":"save","payee":"to-savings","account":"checking","amount":-5000,"next_date":"2026-12-05"}""",
                ),
                record(type = "schedule", id = "rent", json = """{"id":"rent","payee":"landlord","next_date":"2026-12-01"}"""),
            )
        val payees =
            listOf(
                record(type = "payee", id = "to-savings", name = "Savings", json = """{"id":"to-savings","transfer_acct":"savings"}"""),
                record(type = "payee", id = "landlord", name = "North Apartments"),
            )

        val upcoming = liveScheduleSummaries(schedules, payees, emptyList(), unnamed = UNNAMED_SCHEDULE)

        assertEquals(listOf(null, "savings"), upcoming.map { it.transferAccountId })
    }

    @Test
    fun aScheduleWithoutANameOrPayeeUsesTheGivenName() {
        val schedules = listOf(record(type = "schedule", id = "bare", json = """{"id":"bare","next_date":"2026-12-01"}"""))

        val upcoming = liveScheduleSummaries(schedules, emptyList(), emptyList(), unnamed = UNNAMED_SCHEDULE)

        assertEquals(listOf(UNNAMED_SCHEDULE), upcoming.map { it.name })
    }

    @Test
    fun showsAScheduleCreatedOnThisDeviceUntilActualHasIt() {
        val queued =
            listOf(
                scheduleAction(
                    id = "create-gym",
                    recordId = "gym",
                    action = "create",
                    patchJson =
                        """{"fields":{"accountId":"checking","payeeId":"club","amountOp":"isbetween",""" +
                            """"amountRangeMinor":{"num1":-5000,"num2":-4000},"postsTransaction":true,""" +
                            """"date":{"frequency":"monthly","start":"2026-12-03"}}}""",
                ),
                scheduleAction(id = "create-broken", recordId = "broken", action = "create", patchJson = """{"fields":{}}"""),
            )
        val payees = listOf(record(type = "payee", id = "club", name = "Climbing club"))
        val accounts = listOf(record(type = "account", id = "checking", name = "Household Checking"))

        val gym = liveScheduleSummaries(emptyList(), payees, accounts, queued, UNNAMED_SCHEDULE).single()

        assertEquals("Climbing club", gym.name)
        assertEquals("2026-12-03", gym.nextDate)
        assertEquals(-5_000L to -4_000L, gym.amountRangeMinor)
        assertEquals("Household Checking", gym.accountName)
        assertTrue(gym.postsTransaction)
        val confirmed = record(type = "schedule", id = "gym", json = """{"id":"gym","name":"Gym","next_date":"2026-12-03"}""")
        assertEquals("Gym", liveScheduleSummaries(listOf(confirmed), payees, accounts, queued, UNNAMED_SCHEDULE).single().name)
    }
}

private const val UNNAMED_SCHEDULE = "Unnamed schedule"

private fun scheduleAction(
    id: String,
    recordId: String,
    action: String,
    patchJson: String,
) = OutboxOperationEntity(
    operationId = id,
    idempotencyKey = "schedule-action:$id",
    budgetId = "budget",
    recordType = "schedule-action",
    recordId = recordId,
    action = action,
    baseRevision = null,
    baseSnapshotJson = null,
    patchJson = patchJson,
    optimisticJson = null,
    optimisticRecordDate = null,
    optimisticAccountId = null,
    optimisticCategoryId = null,
    optimisticPayeeId = null,
    optimisticAmountMinor = null,
    optimisticBudgetMonth = null,
    status = "queued",
    attemptCount = 0,
    serverOperationId = null,
    lastErrorCode = null,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
)

private fun queuedBudgetMutation(
    kind: BudgetReorderKind,
    itemId: String,
    payload: String,
) = QueuedBudgetReorder(
    budgetId = "budget",
    scopeId = "budget-2026-11",
    kind = kind,
    itemId = itemId,
    targetId = null,
    desiredOrder = emptyList(),
    encryptionPassword = null,
    payloadJson = payload,
)

private fun record(
    type: String,
    id: String,
    name: String? = null,
    json: String? = null,
) = BudgetRecordEntity(
    budgetId = "budget",
    recordType = type,
    recordId = id,
    remoteJson = json,
    remoteRevision = "revision",
    localJson = null,
    localDeleted = false,
    remoteDeleted = false,
    syncGeneration = "generation",
    recordDate = null,
    accountId = null,
    categoryId = null,
    payeeId = null,
    amountMinor = null,
    budgetMonth = null,
    displayName = name,
)
