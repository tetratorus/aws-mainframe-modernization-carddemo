package com.carddemo.online.auth;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Screen header metadata populated by POPULATE-HEADER-INFO (COTTL01Y.cpy).
 */
public record ScreenHeader(
        String title01,
        String title02,
        String tranId,
        String programName,
        String currentDate,
        String currentTime,
        String applId,
        String sysId
) {
    public static final String CCDA_TITLE01 = "AWS Mainframe Modernization";
    public static final String CCDA_TITLE02 = "CardDemo";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MM/dd/yy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static ScreenHeader forProgram(String tranId, String programName) {
        LocalDateTime now = LocalDateTime.now();
        return new ScreenHeader(
                CCDA_TITLE01,
                CCDA_TITLE02,
                tranId,
                programName,
                now.format(DATE_FMT),
                now.format(TIME_FMT),
                "CARDDEMO",
                "CICS"
        );
    }
}
