package com.carddemo.shared.seed;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.entity.DisclosureGroup;
import com.carddemo.shared.entity.DisclosureGroupId;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategory;
import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.entity.TransactionCategoryBalanceId;
import com.carddemo.shared.entity.TransactionCategoryId;
import com.carddemo.shared.entity.TransactionType;
import com.carddemo.shared.entity.User;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.CustomerRepository;
import com.carddemo.shared.repository.DisclosureGroupRepository;
import com.carddemo.shared.repository.TransactionCategoryBalanceRepository;
import com.carddemo.shared.repository.TransactionCategoryRepository;
import com.carddemo.shared.repository.TransactionRepository;
import com.carddemo.shared.repository.TransactionTypeRepository;
import com.carddemo.shared.repository.UserRepository;
import com.carddemo.shared.util.ZonedDecimalParser;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent seed loader that populates all 10 CardDemo tables from {@code app/data/ASCII/}
 * and decodes {@code USRSEC} from {@code app/data/EBCDIC/AWS.M2.CARDDEMO.USRSEC.PS} (IBM037).
 */
@Component
public class CardDemoSeedLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CardDemoSeedLoader.class);
    private static final Charset EBCDIC_CP037 = Charset.forName("IBM037");
    private static final int USRSEC_RECLEN = 80;

    private final boolean seedEnabled;
    private final String configuredDataDir;

    private final AccountRepository accountRepository;
    private final CardRepository cardRepository;
    private final CardXrefRepository cardXrefRepository;
    private final CustomerRepository customerRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionCategoryBalanceRepository tcatBalRepository;
    private final DisclosureGroupRepository disclosureGroupRepository;
    private final TransactionTypeRepository transactionTypeRepository;
    private final TransactionCategoryRepository transactionCategoryRepository;
    private final UserRepository userRepository;

    public CardDemoSeedLoader(
            @Value("${carddemo.seed.enabled:true}") boolean seedEnabled,
            @Value("${carddemo.seed.data-dir:../../app/data}") String configuredDataDir,
            AccountRepository accountRepository,
            CardRepository cardRepository,
            CardXrefRepository cardXrefRepository,
            CustomerRepository customerRepository,
            TransactionRepository transactionRepository,
            TransactionCategoryBalanceRepository tcatBalRepository,
            DisclosureGroupRepository disclosureGroupRepository,
            TransactionTypeRepository transactionTypeRepository,
            TransactionCategoryRepository transactionCategoryRepository,
            UserRepository userRepository) {
        this.seedEnabled = seedEnabled;
        this.configuredDataDir = configuredDataDir;
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
        this.tcatBalRepository = tcatBalRepository;
        this.disclosureGroupRepository = disclosureGroupRepository;
        this.transactionTypeRepository = transactionTypeRepository;
        this.transactionCategoryRepository = transactionCategoryRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        if (!seedEnabled) {
            log.info("CardDemo seed loader disabled");
            return;
        }
        seedAll();
    }

    @Transactional
    public void seedAll() throws IOException {
        Path dataDir = resolveDataDir();
        if (dataDir == null) {
            log.warn("CardDemo data directory not found (configured: {}); skipping seed", configuredDataDir);
            return;
        }
        Path asciiDir = dataDir.resolve("ASCII");
        Path ebcdicDir = dataDir.resolve("EBCDIC");

        seedAccounts(asciiDir.resolve("acctdata.txt"));
        seedCards(asciiDir.resolve("carddata.txt"));
        seedCardXref(asciiDir.resolve("cardxref.txt"));
        seedCustomers(asciiDir.resolve("custdata.txt"));
        seedTransactions(asciiDir.resolve("dailytran.txt"));
        seedTransactionCategoryBalances(asciiDir.resolve("tcatbal.txt"));
        seedDisclosureGroups(asciiDir.resolve("discgrp.txt"));
        seedTransactionTypes(asciiDir.resolve("trantype.txt"));
        seedTransactionCategories(asciiDir.resolve("trancatg.txt"));
        seedUsers(ebcdicDir.resolve("AWS.M2.CARDDEMO.USRSEC.PS"));
    }

    private Path resolveDataDir() {
        List<Path> candidates = List.of(
                Path.of(configuredDataDir),
                Path.of("../../app/data"),
                Path.of("../app/data"),
                Path.of("app/data"),
                Path.of("/app/data")
        );
        for (Path candidate : candidates) {
            Path normalized = candidate.toAbsolutePath().normalize();
            if (Files.isDirectory(normalized.resolve("ASCII"))) {
                return normalized;
            }
        }
        return null;
    }

    private void seedAccounts(Path file) throws IOException {
        if (accountRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<Account> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 112) continue;
            Account a = new Account();
            a.setAcctId(Long.parseLong(slice(line, 0, 11)));
            a.setActiveStatus(slice(line, 11, 12));
            a.setCurrBal(ZonedDecimalParser.parse(slice(line, 12, 24), 2));
            a.setCreditLimit(ZonedDecimalParser.parse(slice(line, 24, 36), 2));
            a.setCashCreditLimit(ZonedDecimalParser.parse(slice(line, 36, 48), 2));
            a.setOpenDate(slice(line, 48, 58));
            a.setExpirationDate(slice(line, 58, 68));
            a.setReissueDate(slice(line, 68, 78));
            a.setCurrCycCredit(ZonedDecimalParser.parse(slice(line, 78, 90), 2));
            a.setCurrCycDebit(ZonedDecimalParser.parse(slice(line, 90, 102), 2));
            // CardDemo seed files place the disclosure group ID (e.g. A000000000) at cols 102..112
            // with cols 112..122 blank; preserve copybook layout when cols 112..122 are populated.
            String field102 = slice(line, 102, 112);
            String field112 = slice(line, 112, 122);
            if (field112.isEmpty() && !field102.isEmpty() && Character.isLetter(field102.charAt(0))) {
                a.setAddrZip("");
                a.setGroupId(field102);
            } else {
                a.setAddrZip(field102);
                a.setGroupId(field112);
            }
            batch.add(a);
        }
        accountRepository.saveAll(batch);
        log.info("Seeded {} accounts", batch.size());
    }

    private void seedCards(Path file) throws IOException {
        if (cardRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<Card> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 91) continue;
            Card c = new Card();
            c.setCardNum(slice(line, 0, 16));
            c.setAcctId(Long.parseLong(slice(line, 16, 27)));
            c.setCvvCd(Integer.parseInt(slice(line, 27, 30)));
            c.setEmbossedName(slice(line, 30, 80));
            c.setExpirationDate(slice(line, 80, 90));
            c.setActiveStatus(slice(line, 90, 91));
            batch.add(c);
        }
        cardRepository.saveAll(batch);
        log.info("Seeded {} cards", batch.size());
    }

    private void seedCardXref(Path file) throws IOException {
        if (cardXrefRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<CardXref> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 36) continue;
            CardXref x = new CardXref(
                    slice(line, 0, 16),
                    Long.parseLong(slice(line, 16, 25)),
                    Long.parseLong(slice(line, 25, 36))
            );
            batch.add(x);
        }
        cardXrefRepository.saveAll(batch);
        log.info("Seeded {} card_xref rows", batch.size());
    }

    private void seedCustomers(Path file) throws IOException {
        if (customerRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<Customer> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 332) continue;
            Customer c = new Customer();
            c.setCustId(Long.parseLong(slice(line, 0, 9)));
            c.setFirstName(slice(line, 9, 34));
            c.setMiddleName(slice(line, 34, 59));
            c.setLastName(slice(line, 59, 84));
            c.setAddrLine1(slice(line, 84, 134));
            c.setAddrLine2(slice(line, 134, 184));
            c.setAddrLine3(slice(line, 184, 234));
            c.setAddrStateCd(slice(line, 234, 236));
            c.setAddrCountryCd(slice(line, 236, 239));
            c.setAddrZip(slice(line, 239, 249));
            c.setPhoneNum1(slice(line, 249, 264));
            c.setPhoneNum2(slice(line, 264, 279));
            String ssnStr = slice(line, 279, 288);
            c.setSsn(ssnStr.isEmpty() ? null : Long.parseLong(ssnStr));
            c.setGovtIssuedId(slice(line, 288, 308));
            c.setDobYyyyMmDd(slice(line, 308, 318));
            c.setEftAccountId(slice(line, 318, 328));
            c.setPriCardHolderInd(slice(line, 328, 329));
            String ficoStr = slice(line, 329, 332);
            c.setFicoCreditScore(ficoStr.isEmpty() ? null : Integer.parseInt(ficoStr));
            batch.add(c);
        }
        customerRepository.saveAll(batch);
        log.info("Seeded {} customers", batch.size());
    }

    private void seedTransactions(Path file) throws IOException {
        if (transactionRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<Transaction> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 304) continue;
            Transaction t = new Transaction();
            t.setTranId(slice(line, 0, 16));
            t.setTranTypeCd(slice(line, 16, 18));
            t.setTranCatCd(Integer.parseInt(slice(line, 18, 22)));
            t.setTranSource(slice(line, 22, 32));
            t.setTranDesc(slice(line, 32, 132));
            t.setTranAmt(ZonedDecimalParser.parse(slice(line, 132, 143), 2));
            String merchId = slice(line, 143, 152);
            t.setMerchantId(merchId.isEmpty() ? null : Long.parseLong(merchId));
            t.setMerchantName(slice(line, 152, 202));
            t.setMerchantCity(slice(line, 202, 252));
            t.setMerchantZip(slice(line, 252, 262));
            t.setCardNum(slice(line, 262, 278));
            t.setOrigTs(slice(line, 278, 304));
            t.setProcTs(slice(line, 304, 330));
            batch.add(t);
        }
        transactionRepository.saveAll(batch);
        log.info("Seeded {} transactions", batch.size());
    }

    private void seedTransactionCategoryBalances(Path file) throws IOException {
        if (tcatBalRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<TransactionCategoryBalance> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 28) continue;
            TransactionCategoryBalanceId id = new TransactionCategoryBalanceId(
                    Long.parseLong(slice(line, 0, 11)),
                    slice(line, 11, 13),
                    Integer.parseInt(slice(line, 13, 17))
            );
            batch.add(new TransactionCategoryBalance(id, ZonedDecimalParser.parse(slice(line, 17, 28), 2)));
        }
        tcatBalRepository.saveAll(batch);
        log.info("Seeded {} transaction_category_balances", batch.size());
    }

    private void seedDisclosureGroups(Path file) throws IOException {
        if (disclosureGroupRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<DisclosureGroup> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 22) continue;
            DisclosureGroupId id = new DisclosureGroupId(
                    slice(line, 0, 10),
                    slice(line, 10, 12),
                    Integer.parseInt(slice(line, 12, 16))
            );
            batch.add(new DisclosureGroup(id, ZonedDecimalParser.parse(slice(line, 16, 22), 2)));
        }
        disclosureGroupRepository.saveAll(batch);
        log.info("Seeded {} disclosure_groups", batch.size());
    }

    private void seedTransactionTypes(Path file) throws IOException {
        if (transactionTypeRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<TransactionType> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 2) continue;
            batch.add(new TransactionType(slice(line, 0, 2), slice(line, 2, 52)));
        }
        transactionTypeRepository.saveAll(batch);
        log.info("Seeded {} transaction_types", batch.size());
    }

    private void seedTransactionCategories(Path file) throws IOException {
        if (transactionCategoryRepository.count() > 0 || !Files.exists(file)) {
            return;
        }
        List<TransactionCategory> batch = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            if (line.length() < 6) continue;
            TransactionCategoryId id = new TransactionCategoryId(
                    slice(line, 0, 2),
                    Integer.parseInt(slice(line, 2, 6))
            );
            batch.add(new TransactionCategory(id, slice(line, 6, 56)));
        }
        transactionCategoryRepository.saveAll(batch);
        log.info("Seeded {} transaction_categories", batch.size());
    }

    private void seedUsers(Path ebcdicFile) throws IOException {
        if (userRepository.count() > 0 || !Files.exists(ebcdicFile)) {
            return;
        }
        byte[] raw = Files.readAllBytes(ebcdicFile);
        List<User> batch = new ArrayList<>();
        for (int offset = 0; offset + USRSEC_RECLEN <= raw.length; offset += USRSEC_RECLEN) {
            String rec = new String(raw, offset, USRSEC_RECLEN, EBCDIC_CP037);
            String userId = slice(rec, 0, 8);
            if (userId.isEmpty()) continue;
            User u = new User(
                    userId,
                    slice(rec, 8, 28),
                    slice(rec, 28, 48),
                    slice(rec, 48, 56),
                    slice(rec, 56, 57)
            );
            batch.add(u);
        }
        userRepository.saveAll(batch);
        log.info("Seeded {} users from EBCDIC USRSEC", batch.size());
    }

    private static String slice(String s, int start, int end) {
        if (start >= s.length()) {
            return "";
        }
        return s.substring(start, Math.min(end, s.length())).trim();
    }
}
