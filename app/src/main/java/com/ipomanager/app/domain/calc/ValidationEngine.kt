package com.ipomanager.app.domain.calc

import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money

data class ValidationIssue(
    val recordType: String,
    val recordCode: String,
    val code: String,
    val severity: CheckSeverity,
    val message: String,
)

/**
 * Workbook-derived integrity checks. Never mutates or hides data: every
 * violation is reported with the record that needs attention.
 */
object ValidationEngine {

    fun validate(engine: FinancialEngine): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        val snapshot = engine

        // ---- Applications ----
        for (a in snapshot.applications) {
            val code = a.app.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("APPLICATION", code, c, sev, msg)
            }
            if (a.ipo == null) add("APP_MISSING_IPO", CheckSeverity.MISMATCH, "Unknown IPO")
            if (a.account == null) add("APP_MISSING_ACCOUNT", CheckSeverity.MISMATCH, "Unknown account")
            if (a.ipoPrice == null) add("APP_MISSING_PRICE", CheckSeverity.ACTION_REQUIRED, "IPO price missing")
            val dup = a.app.applicationNumber?.trim().orEmpty().isNotEmpty() &&
                snapshot.applications.count {
                    it.app.applicationNumber?.trim().orEmpty() == a.app.applicationNumber?.trim().orEmpty()
                } > 1
            if (dup) add("APP_DUPLICATE_NUMBER", CheckSeverity.MISMATCH, "Duplicate application number")
            if (Money.round2(a.released + a.actualDebit - a.moneyCommitted).signum() > 0) {
                add("APP_RELEASE_DEBIT_EXCEEDS_COMMITTED", CheckSeverity.MISMATCH, "Release + debit exceeds money committed")
            }
            if (a.app.applicationMethod == ApplicationMethod.SELF && Money.isPositive(a.friendFundsLinked)) {
                add("APP_FRIEND_FUNDS_ON_SELF", CheckSeverity.MISMATCH, "Friend funds linked to Self application")
            }
            if (Money.round2(a.friendFundsLinked - a.applicationAmount).signum() > 0) {
                add("APP_LINKED_EXCEEDS_AMOUNT", CheckSeverity.MISMATCH, "Funds linked exceed application amount")
            }
            if (a.sharesSold > a.sharesAllotted) {
                add("APP_SOLD_EXCEEDS_ALLOTTED", CheckSeverity.MISMATCH, "Shares sold exceed shares allotted")
            }
            if (a.sharesAllotted > a.sharesApplied) {
                add("APP_ALLOTTED_EXCEEDS_APPLIED", CheckSeverity.MISMATCH, "Shares allotted exceed shares applied")
            }
            if (a.sales.isNotEmpty() && a.allotmentResult != AllotmentResult.ALLOTTED) {
                add("APP_SALE_WITHOUT_ALLOTMENT", CheckSeverity.MISMATCH, "Sale exists without an allotted allotment")
            }
            if (a.app.applicationMethod == ApplicationMethod.FRIEND &&
                a.app.mandateStatus == MandateStatus.APPROVED &&
                Money.round2(a.applicationAmount - a.friendFundsLinked).signum() > 0
            ) {
                add("APP_FRIEND_INSUFFICIENT_FUNDS", CheckSeverity.ACTION_REQUIRED, "Link friend funds for approved application")
            }
            if (a.app.applicationMethod == ApplicationMethod.FRIEND && a.actualDebit > a.friendFundsLinked) {
                add("APP_FRIEND_INSUFFICIENT_FOR_DEBIT", CheckSeverity.MISMATCH, "Actual debit exceeds friend funds linked")
            }
            if (a.app.applicationStage != ApplicationStage.DRAFT && a.app.lots <= 0) {
                add("APP_INVALID_LOTS", CheckSeverity.ACTION_REQUIRED, "Number of lots must be > 0")
            }
            if (a.app.applicationStage == ApplicationStage.REJECTED && a.allotmentResult != null) {
                add("APP_REJECTED_WITH_ALLOTMENT", CheckSeverity.MISMATCH, "Rejected application has an allotment")
            }
            if (a.status == ApplicationStatus.ALLOTMENT_PENDING) {
                add("APP_ALLOTMENT_PENDING", CheckSeverity.ACTION_REQUIRED, "Record allotment result")
            }
            if (a.refundPending.signum() > 0) {
                add("APP_REFUND_PENDING", CheckSeverity.PENDING, "Refund pending ${Money.formatIndian(a.refundPending, true)}")
            }
            if (a.saleCreditPending.signum() > 0) {
                add("APP_SALE_CREDIT_PENDING", CheckSeverity.PENDING, "Sale credit pending ${Money.formatIndian(a.saleCreditPending, true)}")
            }
        }

        // ---- Allotments ----
        for (alt in snapshot.allotments) {
            val code = alt.allotment.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("ALLOTMENT", code, c, sev, msg)
            }
            val app = snapshot.appById[alt.allotment.applicationId]
            if (app == null) {
                add("ALT_UNKNOWN_APPLICATION", CheckSeverity.MISMATCH, "Unknown application")
                continue
            }
            val appComp = snapshot.applicationsById[app.id]
            if (snapshot.allotments.count { it.allotment.applicationId == app.id } > 1) {
                add("ALT_DUPLICATE", CheckSeverity.MISMATCH, "More than one allotment for application")
            }
            if (alt.allotment.result == AllotmentResult.ALLOTTED && alt.allotment.sharesAllotted <= 0) {
                add("ALT_MISSING_SHARES", CheckSeverity.ACTION_REQUIRED, "Allotted result requires shares > 0")
            }
            if (appComp != null && alt.allotment.sharesAllotted > appComp.sharesApplied) {
                add("ALT_SHARES_EXCEED_APPLIED", CheckSeverity.MISMATCH, "Shares allotted exceed shares applied")
            }
            if (alt.allotment.result == AllotmentResult.NOT_ALLOTTED && alt.allotment.sharesAllotted != 0) {
                add("ALT_NOT_ALLOTTED_WITH_SHARES", CheckSeverity.MISMATCH, "Not Allotted must have zero shares")
            }
            if (alt.allotment.result == AllotmentResult.ALLOTTED && alt.amountDebited.signum() <= 0) {
                add("ALT_MISSING_INVESTMENT", CheckSeverity.ACTION_REQUIRED, "No investment value / debit")
            }
            if (appComp != null && alt.amountDebited > appComp.moneyCommitted) {
                add("ALT_EXCEEDS_COMMITTED", CheckSeverity.MISMATCH, "Allotment debit exceeds money committed")
            }
            if (alt.refundStillPending.signum() > 0) {
                add("ALT_REFUND_PENDING", CheckSeverity.PENDING, "Refund still pending ${Money.formatIndian(alt.refundStillPending, true)}")
            }
        }

        // ---- Allocations ----
        for (alc in snapshot.allocations) {
            val code = alc.allocation.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("ALLOCATION", code, c, sev, msg)
            }
            val app = snapshot.appById[alc.allocation.applicationId]
            if (app == null) {
                add("ALC_UNKNOWN_APPLICATION", CheckSeverity.MISMATCH, "Unknown application")
                continue
            }
            if (app.applicationMethod == ApplicationMethod.SELF) {
                add("ALC_SELF_APPLICATION", CheckSeverity.MISMATCH, "Funds allocated to a Self application")
            }
            val appComp = snapshot.applicationsById[app.id]
            if (appComp != null && appComp.friendFundsLinked > appComp.applicationAmount) {
                add("ALC_EXCEEDS_APPLICATION", CheckSeverity.MISMATCH, "Allocations exceed application amount")
            }
            if (alc.allocation.transferId == null) {
                add("ALC_MISSING_SOURCE_TRANSFER", CheckSeverity.PENDING, "Source transfer unknown")
            }
            if (alc.allocation.amountUsed.signum() <= 0) {
                add("ALC_ZERO_AMOUNT", CheckSeverity.ACTION_REQUIRED, "Allocation amount must be > 0")
            }
            if (alc.freeBalanceThatDay.signum() < 0) {
                add("ALC_NEGATIVE_FRIEND_BALANCE", CheckSeverity.MISMATCH, "Allocation exceeds friend balance held on that date")
            }
        }

        // ---- Transfers ----
        for (t in snapshot.transfers) {
            val code = t.transfer.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("TRANSFER", code, c, sev, msg)
            }
            if (t.unusedFromTransfer.signum() < 0) {
                add("TRF_UNUSED_NEGATIVE", CheckSeverity.MISMATCH, "Allocations and returns exceed transfer amount")
            }
            if (t.unusedFromTransfer.signum() > 0) {
                add("TRF_UNUSED_PENDING", CheckSeverity.PENDING, "Unused transfer balance ${Money.formatIndian(t.unusedFromTransfer, true)}")
            }
            val sender = snapshot.accountById[t.transfer.senderAccountId]
            if (sender != null && sender.ownerType != OwnerType.SELF) {
                add("TRF_SENDER_NOT_SELF", CheckSeverity.ACTION_REQUIRED, "Sender account is not a Self account")
            }
            if (snapshot.accountById[t.transfer.senderAccountId] == null) {
                add("TRF_UNKNOWN_SENDER", CheckSeverity.MISMATCH, "Unknown sender account")
            }
        }

        // ---- Sales / bank credits ----
        for (s in snapshot.sales) {
            val code = s.sale.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("SALE", code, c, sev, msg)
            }
            if (s.ipoId == null) {
                add("SAL_UNKNOWN_APPLICATION", CheckSeverity.MISMATCH, "Unknown application")
                continue
            }
            if (s.remainingAfter < 0) {
                add("SAL_EXCEEDS_HELD", CheckSeverity.MISMATCH, "Sold more shares than allotted")
            }
            if (s.creditStatus == CreditStatus.MISMATCH) {
                add("SAL_CREDITS_EXCEED_NET", CheckSeverity.MISMATCH, "Bank credits exceed net sale amount")
            }
            if (s.creditPending.signum() > 0) {
                add("SAL_CREDIT_PENDING", CheckSeverity.PENDING, "Bank credit pending ${Money.formatIndian(s.creditPending, true)}")
            }
            val appComp = snapshot.applicationsById[s.sale.applicationId]
            if (appComp != null && appComp.allotmentResult != AllotmentResult.ALLOTTED) {
                add("SAL_NO_ALLOTMENT", CheckSeverity.MISMATCH, "Sale on application without an Allotted allotment")
            }
        }
        for (c in snapshot.bankCredits) {
            val code = c.credit.code
            fun add(cd: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("BANK_CREDIT", code, cd, sev, msg)
            }
            if (c.credit.amountCredited.signum() <= 0) {
                add("CRD_INVALID_AMOUNT", CheckSeverity.ACTION_REQUIRED, "Amount credited must be > 0")
            }
            if (snapshot.saleById[c.credit.saleId] == null) {
                add("CRD_UNKNOWN_SALE", CheckSeverity.MISMATCH, "Unknown sale")
            }
            if (snapshot.accountById[c.credit.accountId] == null) {
                add("CRD_UNKNOWN_ACCOUNT", CheckSeverity.MISMATCH, "Unknown credited account")
            }
        }

        // ---- Returns ----
        for (r in snapshot.returns) {
            val code = r.record.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("RETURN", code, c, sev, msg)
            }
            if (r.record.status == ReturnStatus.RECEIVED && r.record.receivedDate == null) {
                add("RET_RECEIVED_WITHOUT_DATE", CheckSeverity.ACTION_REQUIRED, "Received return requires received date")
            }
            if (r.record.status == ReturnStatus.REQUESTED) {
                add("RET_REQUESTED_PENDING", CheckSeverity.PENDING, "Return requested but not received")
            }
            if (r.record.status == ReturnStatus.RECEIVED && r.record.receivedInAccountId != null &&
                snapshot.accountById[r.record.receivedInAccountId] == null
            ) {
                add("RET_UNKNOWN_ACCOUNT", CheckSeverity.MISMATCH, "Unknown received-in account")
            }
            if (r.record.transferId != null && snapshot.transferById[r.record.transferId] == null) {
                add("RET_UNKNOWN_TRANSFER", CheckSeverity.MISMATCH, "Unknown linked transfer")
            }
        }

        // ---- Refunds ----
        for (r in snapshot.refunds) {
            val code = r.refund.code
            fun add(c: String, sev: CheckSeverity, msg: String) {
                issues += ValidationIssue("REFUND", code, c, sev, msg)
            }
            val appComp = snapshot.applicationsById[r.refund.applicationId]
            if (appComp == null) {
                add("RFD_UNKNOWN_APPLICATION", CheckSeverity.MISMATCH, "Unknown application")
                continue
            }
            if (r.refund.amountReleased.signum() <= 0) {
                add("RFD_INVALID_AMOUNT", CheckSeverity.ACTION_REQUIRED, "Refund amount must be > 0")
            }
            if (Money.round2(appComp.released + appComp.actualDebit - appComp.moneyCommitted).signum() > 0) {
                add("RFD_EXCEEDS_ELIGIBLE", CheckSeverity.MISMATCH, "Refunds released exceed eligible amount")
            }
            if (snapshot.accountById[r.refund.releasedToAccountId] == null) {
                add("RFD_UNKNOWN_ACCOUNT", CheckSeverity.MISMATCH, "Unknown released-to account")
            }
        }

        // ---- Pool-level ----
        val rec = snapshot.reconciliation()
        if (rec.availableForNewIpo.signum() < 0) {
            issues += ValidationIssue(
                "FUND_POOL", "FRIEND_POOL", "POOL_NEGATIVE", CheckSeverity.MISMATCH,
                "Friend available balance is negative: ${Money.formatIndian(rec.availableForNewIpo, true)}",
            )
        }
        if (rec.unexplainedDifference.signum() != 0) {
            issues += ValidationIssue(
                "FUND_POOL", "FRIEND_POOL", "POOL_RECON_MISMATCH", CheckSeverity.MISMATCH,
                "Friend reconciliation difference: ${Money.formatIndian(rec.unexplainedDifference, true)}",
            )
        }
        return issues
    }

    fun rowCheckSeverity(engine: FinancialEngine, applicationId: Long): CheckSeverity {
        val app = engine.applicationsById[applicationId] ?: return CheckSeverity.MISMATCH
        return app.rowCheck.severity
    }
}
