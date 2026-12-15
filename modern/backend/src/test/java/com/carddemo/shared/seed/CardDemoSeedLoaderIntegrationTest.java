package com.carddemo.shared.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Transaction;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class CardDemoSeedLoaderIntegrationTest {

    @Autowired private CardDemoSeedLoader seedLoader;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CardRepository cardRepository;
    @Autowired private CardXrefRepository cardXrefRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionCategoryBalanceRepository tcatBalRepository;
    @Autowired private DisclosureGroupRepository disclosureGroupRepository;
    @Autowired private TransactionTypeRepository transactionTypeRepository;
    @Autowired private TransactionCategoryRepository transactionCategoryRepository;
    @Autowired private UserRepository userRepository;

    @Test
    void seedsAllTenTablesIdempotentlyWithExactValues() throws Exception {
        assertCounts();

        Account acct1 = accountRepository.findById(1L).orElseThrow();
        assertThat(acct1.getActiveStatus()).isEqualTo("Y");
        assertThat(acct1.getCurrBal()).isEqualByComparingTo("194.00");
        assertThat(acct1.getCreditLimit()).isEqualByComparingTo("2020.00");
        assertThat(acct1.getGroupId()).isEqualTo("A000000000");

        Transaction posTran = transactionRepository.findById("0000000000683580").orElseThrow();
        assertThat(posTran.getTranAmt()).isEqualByComparingTo("504.77");

        Transaction negTran = transactionRepository.findById("0000000001774260").orElseThrow();
        assertThat(negTran.getTranAmt()).isEqualByComparingTo("-919.00");

        User admin = userRepository.findById("ADMIN001").orElseThrow();
        assertThat(admin.getFirstName()).isEqualTo("MARGARET");
        assertThat(admin.getLastName()).isEqualTo("GOLD");
        assertThat(admin.getPassword()).isEqualTo("PASSWORD");
        assertThat(admin.getUserType()).isEqualTo("A");

        // Running seedAll() again must be a no-op
        seedLoader.seedAll();
        assertCounts();
    }

    private void assertCounts() {
        assertThat(accountRepository.count()).isEqualTo(50);
        assertThat(cardRepository.count()).isEqualTo(50);
        assertThat(cardXrefRepository.count()).isEqualTo(50);
        assertThat(customerRepository.count()).isEqualTo(50);
        assertThat(transactionRepository.count()).isEqualTo(300);
        assertThat(tcatBalRepository.count()).isEqualTo(50);
        assertThat(disclosureGroupRepository.count()).isEqualTo(51);
        assertThat(transactionTypeRepository.count()).isEqualTo(7);
        assertThat(transactionCategoryRepository.count()).isEqualTo(18);
        assertThat(userRepository.count()).isEqualTo(10);
    }
}
