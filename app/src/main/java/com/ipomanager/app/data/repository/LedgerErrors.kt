package com.ipomanager.app.data.repository

sealed class LedgerException(message: String) : Exception(message)

/** Hard block: required field missing, invalid value or duplicate. */
class ValidationException(message: String) : LedgerException(message)

class NotFoundException(message: String) : LedgerException(message)

/** Soft-delete/delete blocked by active dependants. */
class DependencyBlockedException(
    val recordType: String,
    val blockers: List<String>,
) : LedgerException(
    "Cannot remove ${recordType.lowercase()}: " + blockers.joinToString("; ")
)

/** Operation needs explicit override with a mandatory reason. */
class OverrideRequiredException(message: String) : LedgerException(message)
