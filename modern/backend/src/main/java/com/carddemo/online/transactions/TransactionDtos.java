package com.carddemo.online.transactions;

import java.math.BigDecimal;
import java.util.List;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    public record TransactionListItemDto(
            String tranId,
            String date,
            String tranDesc,
            BigDecimal tranAmt,
            String tranAmtFormatted,
            String cardNum
    ) {
    }

    public record TransactionListResponse(
            List<TransactionListItemDto> items,
            int pageNum,
            boolean hasNextPage,
            boolean hasPrevPage,
            String firstTranId,
            String lastTranId,
            String message
    ) {
    }

    public record TransactionDetailDto(
            String tranId,
            String cardNum,
            String tranTypeCd,
            Integer tranCatCd,
            String tranSource,
            BigDecimal tranAmt,
            String tranAmtFormatted,
            String tranDesc,
            String origTs,
            String procTs,
            Long merchantId,
            String merchantName,
            String merchantCity,
            String merchantZip
    ) {
    }

    public record TransactionLastTemplateDto(
            String tranTypeCd,
            String tranCatCd,
            String tranSource,
            String tranAmtFormatted,
            String tranDesc,
            String origDate,
            String procDate,
            String merchantId,
            String merchantName,
            String merchantCity,
            String merchantZip
    ) {
    }

    public record TransactionAddRequest(
            String acctId,
            String cardNum,
            String tranTypeCd,
            String tranCatCd,
            String tranSource,
            String tranDesc,
            String tranAmt,
            String origDate,
            String procDate,
            String merchantId,
            String merchantName,
            String merchantCity,
            String merchantZip,
            String confirm
    ) {
    }

    public record TransactionAddResponse(
            boolean created,
            boolean confirmationRequired,
            String tranId,
            String acctId,
            String cardNum,
            String tranAmtFormatted,
            String message
    ) {
    }

    public record BillPaymentLookupResponse(
            String acctId,
            BigDecimal currentBalance,
            String currentBalanceFormatted,
            boolean payable,
            String message
    ) {
    }

    public record BillPaymentRequest(
            String acctId,
            String confirm
    ) {
    }

    public record BillPaymentResponse(
            boolean paid,
            boolean confirmationRequired,
            boolean cleared,
            String acctId,
            BigDecimal currentBalance,
            String currentBalanceFormatted,
            String tranId,
            String message
    ) {
    }

    public record ReportSubmitRequest(
            String reportType,
            String startMonth,
            String startDay,
            String startYear,
            String endMonth,
            String endDay,
            String endYear,
            String confirm
    ) {
    }

    public record ReportSubmitResponse(
            boolean submitted,
            boolean confirmationRequired,
            boolean cleared,
            String jobId,
            String reportType,
            String reportName,
            String startDate,
            String endDate,
            String status,
            String message
    ) {
    }

    public record ReportJobSummaryDto(
            String jobId,
            String reportType,
            String reportName,
            String startDate,
            String endDate,
            String status,
            String submittedAt,
            String completedAt,
            int transactionCount,
            BigDecimal totalAmount,
            String errorMessage,
            List<TransactionListItemDto> transactions,
            List<String> reportLines
    ) {
    }

    public record ErrorResponse(
            String message,
            String field
    ) {
    }
}
