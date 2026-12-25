package app.tandemforactual.data.database

/** The SQL of the Activity window reads, kept as constants so a test can ask SQLite how it runs each one. */
object ActivityWindowSql {
    const val DATED_OLDER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND recordDate IS NOT NULL AND recordDate <= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId <= :cursorId)))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val DATED_NEWER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND recordDate IS NOT NULL AND recordDate >= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId >= :cursorId)))
    ORDER BY recordDate ASC, sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val DATED_OLDER_ACCOUNT =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND accountId = :accountId
      AND recordDate IS NOT NULL AND recordDate <= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId <= :cursorId)))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val DATED_NEWER_ACCOUNT =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND accountId = :accountId
      AND recordDate IS NOT NULL AND recordDate >= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId >= :cursorId)))
    ORDER BY recordDate ASC, sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val UNDATED_OLDER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NULL AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId > :cursorId))
    ORDER BY sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val UNDATED_NEWER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NULL AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId))
    ORDER BY sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val PLAIN_SUM_DATED =
        """
    SELECT COALESCE(SUM(amountMinor), 0) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0)) AND parentId IS NULL
      AND accountId = :accountId AND +amountMinor IS NOT NULL
      AND (recordDate > :cursorDate OR (recordDate = :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId))))
    """

    const val PLAIN_SUM_UNDATED =
        """
    SELECT COALESCE(SUM(amountMinor), 0) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0)) AND parentId IS NULL
      AND accountId = :accountId AND +amountMinor IS NOT NULL
      AND (recordDate IS NOT NULL OR (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId)))
    """

    const val SPLIT_SUM_DATED =
        """
    SELECT COALESCE(SUM(p.amountMinor), 0) FROM budget_records p
    WHERE p.budgetId = :budgetId AND p.recordType = 'transaction' AND p.isParent = 1
      AND p.localDeleted = 0
      AND (p.localJson IS NOT NULL OR (p.remoteJson IS NOT NULL AND p.remoteDeleted = 0))
      AND p.accountId = :accountId AND +p.amountMinor IS NOT NULL
      AND EXISTS (
        SELECT 1 FROM budget_records c
        WHERE c.budgetId = p.budgetId AND c.recordType = 'transaction' AND c.parentId = p.recordId
          AND c.isParent = 0 AND c.localDeleted = 0 AND c.accountId = p.accountId
          AND (c.localJson IS NOT NULL OR (c.remoteJson IS NOT NULL AND c.remoteDeleted = 0))
      )
      AND NOT EXISTS (
        SELECT 1 FROM budget_records c
        WHERE c.budgetId = p.budgetId AND c.recordType = 'transaction' AND c.parentId = p.recordId
          AND c.isParent = 0 AND c.localDeleted = 0 AND c.accountId = p.accountId
          AND (c.localJson IS NOT NULL OR (c.remoteJson IS NOT NULL AND c.remoteDeleted = 0))
          AND (c.recordId = :cursorId OR c.recordDate IS NULL OR c.recordDate < :cursorDate OR (c.recordDate = :cursorDate AND (c.sortOrder < :cursorSortOrder OR (c.sortOrder = :cursorSortOrder AND c.recordId > :cursorId))))
      )
    """

    const val SPLIT_SUM_UNDATED =
        """
    SELECT COALESCE(SUM(p.amountMinor), 0) FROM budget_records p
    WHERE p.budgetId = :budgetId AND p.recordType = 'transaction' AND p.isParent = 1
      AND p.localDeleted = 0
      AND (p.localJson IS NOT NULL OR (p.remoteJson IS NOT NULL AND p.remoteDeleted = 0))
      AND p.accountId = :accountId AND +p.amountMinor IS NOT NULL
      AND EXISTS (
        SELECT 1 FROM budget_records c
        WHERE c.budgetId = p.budgetId AND c.recordType = 'transaction' AND c.parentId = p.recordId
          AND c.isParent = 0 AND c.localDeleted = 0 AND c.accountId = p.accountId
          AND (c.localJson IS NOT NULL OR (c.remoteJson IS NOT NULL AND c.remoteDeleted = 0))
      )
      AND NOT EXISTS (
        SELECT 1 FROM budget_records c
        WHERE c.budgetId = p.budgetId AND c.recordType = 'transaction' AND c.parentId = p.recordId
          AND c.isParent = 0 AND c.localDeleted = 0 AND c.accountId = p.accountId
          AND (c.localJson IS NOT NULL OR (c.remoteJson IS NOT NULL AND c.remoteDeleted = 0))
          AND (c.recordId = :cursorId OR (c.recordDate IS NULL AND (c.sortOrder < :cursorSortOrder OR (c.sortOrder = :cursorSortOrder AND c.recordId > :cursorId))))
      )
    """

    const val MONTH_SUMS =
        """
    SELECT COALESCE(SUM(CASE WHEN amountMinor > 0 THEN amountMinor ELSE 0 END), 0) AS inflow,
           COALESCE(SUM(CASE WHEN amountMinor < 0 THEN amountMinor ELSE 0 END), 0) AS outflow,
           COUNT(*) AS total
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate >= :monthStart AND recordDate < :nextMonthStart
    """

    const val LARGEST_FORWARD =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND ABS(COALESCE(amountMinor, 0)) <= :cursorAmountKey
      AND (:hasCursor = 0 OR ABS(COALESCE(amountMinor, 0)) < :cursorAmountKey OR (ABS(COALESCE(amountMinor, 0)) = :cursorAmountKey AND (recordDate < :cursorDate OR (recordDate IS NULL AND :cursorDate IS NOT NULL) OR (recordDate IS :cursorDate AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId > :cursorId))))))
    ORDER BY ABS(COALESCE(amountMinor, 0)) DESC, recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val LARGEST_BACKWARD =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND ABS(COALESCE(amountMinor, 0)) >= :cursorAmountKey
      AND (:hasCursor = 0 OR ABS(COALESCE(amountMinor, 0)) > :cursorAmountKey OR (ABS(COALESCE(amountMinor, 0)) = :cursorAmountKey AND (recordDate > :cursorDate OR (recordDate IS NOT NULL AND :cursorDate IS NULL) OR (recordDate IS :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId))))))
    ORDER BY ABS(COALESCE(amountMinor, 0)) ASC, recordDate ASC, sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val SMALLEST_FORWARD =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND ABS(COALESCE(amountMinor, 0)) >= :cursorAmountKey
      AND (:hasCursor = 0 OR ABS(COALESCE(amountMinor, 0)) > :cursorAmountKey OR (ABS(COALESCE(amountMinor, 0)) = :cursorAmountKey AND (recordDate < :cursorDate OR (recordDate IS NULL AND :cursorDate IS NOT NULL) OR (recordDate IS :cursorDate AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId > :cursorId))))))
    ORDER BY ABS(COALESCE(amountMinor, 0)) ASC, recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val SMALLEST_BACKWARD =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
      AND ABS(COALESCE(amountMinor, 0)) <= :cursorAmountKey
      AND (:hasCursor = 0 OR ABS(COALESCE(amountMinor, 0)) < :cursorAmountKey OR (ABS(COALESCE(amountMinor, 0)) = :cursorAmountKey AND (recordDate > :cursorDate OR (recordDate IS NOT NULL AND :cursorDate IS NULL) OR (recordDate IS :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId))))))
    ORDER BY ABS(COALESCE(amountMinor, 0)) DESC, recordDate ASC, sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val PAYEE_DATED_OLDER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND payeeId IS :payeeId
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NOT NULL AND recordDate <= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId <= :cursorId)))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val PAYEE_DATED_NEWER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND payeeId IS :payeeId
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NOT NULL AND recordDate >= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId >= :cursorId)))
    ORDER BY recordDate ASC, sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val PAYEE_UNDATED_OLDER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND payeeId IS :payeeId
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NULL AND (sortOrder < :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId > :cursorId))
    ORDER BY sortOrder DESC, recordId ASC
    LIMIT :limit
    """

    const val PAYEE_UNDATED_NEWER =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND payeeId IS :payeeId
      AND (:accountId IS NULL OR accountId = :accountId)
      AND recordDate IS NULL AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId < :cursorId))
    ORDER BY sortOrder ASC, recordId DESC
    LIMIT :limit
    """

    const val PAYEE_IDS =
        """
    WITH RECURSIVE ids(id) AS (
      SELECT MIN(payeeId) FROM budget_records
      WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
        AND localDeleted = 0 AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      UNION ALL
      SELECT (SELECT MIN(payeeId) FROM budget_records
        WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
          AND localDeleted = 0 AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
          AND payeeId > ids.id)
      FROM ids WHERE ids.id IS NOT NULL
    )
    SELECT id FROM ids WHERE id IS NOT NULL
    """

    const val HAS_NO_PAYEE =
        """
    SELECT EXISTS (
      SELECT 1 FROM budget_records
      WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0)) AND payeeId IS NULL
    )
    """

    const val ROW_COUNT =
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND (:accountId IS NULL OR accountId = :accountId)
    """

    const val SPLIT_PARTS =
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0 AND parentId = :parentId
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """

    const val SELECTION_ROWS =
        """
    SELECT recordId, COALESCE(amountMinor, 0) AS amountMinor, COALESCE(cleared, 0) AS cleared,
      COALESCE(reconciled, 0) AS reconciled, COALESCE(notes, '') AS notes
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND recordId IN (:recordIds)
    """
}
