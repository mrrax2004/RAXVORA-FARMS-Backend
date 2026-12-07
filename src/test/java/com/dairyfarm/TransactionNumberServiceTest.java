package com.dairyfarm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dairyfarm.model.AppUser;
import com.dairyfarm.model.Customer;
import com.dairyfarm.model.CustomerPayment;
import com.dairyfarm.model.CustomerType;
import com.dairyfarm.model.Farm;
import com.dairyfarm.model.MilkStockTransaction;
import com.dairyfarm.model.MilkStockTransactionType;
import com.dairyfarm.model.PaymentMethod;
import com.dairyfarm.model.TransactionNumberType;
import com.dairyfarm.repository.CustomerPaymentRepository;
import com.dairyfarm.repository.CustomerRepository;
import com.dairyfarm.repository.FarmRepository;
import com.dairyfarm.repository.MilkStockTransactionRepository;
import com.dairyfarm.repository.UserRepository;
import com.dairyfarm.service.TransactionNumberService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:transaction-number-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=15000",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.jwt.expiration-ms=86400000",
        "ADMIN_USERNAME=transaction-number-admin",
        "ADMIN_PASSWORD=secure-transaction-number-password",
        "ADMIN_FARM_NAME=Transaction Number Test Farm",
        "app.farm.time-zone=Asia/Kolkata",
        "app.upload-dir=target/transaction-number-test-uploads"
})
class TransactionNumberServiceTest {
    private static final String TEST_JWT_SECRET = java.util.Base64.getEncoder()
            .encodeToString(new java.security.SecureRandom().generateSeed(48));

    @Autowired private TransactionNumberService numbers;
    @Autowired private FarmRepository farms;
    @Autowired private UserRepository users;
    @Autowired private CustomerRepository customers;
    @Autowired private CustomerPaymentRepository customerPayments;
    @Autowired private MilkStockTransactionRepository stockTransactions;
    @Autowired private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("JWT_SECRET", () -> TEST_JWT_SECRET);
    }

    @Test
    void allocatesUniqueSequentialNumbersForSimultaneousWriters() throws Exception {
        var farmUuid = users.findByUsername("transaction-number-admin").orElseThrow().getFarm().getUuid();
        int workers = 12;
        int allocationsPerWorker = 4;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        try {
            List<Future<List<String>>> tasks = new ArrayList<>();
            for (int worker = 0; worker < workers; worker++) {
                tasks.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting to start.");
                    List<String> allocated = new ArrayList<>();
                    for (int i = 0; i < allocationsPerWorker; i++) {
                        String number = new TransactionTemplate(transactionManager).execute(status -> {
                            Farm farm = farms.findById(farmUuid).orElseThrow();
                            return numbers.next(farm, TransactionNumberType.MPR, LocalDate.of(2026, 6, 15));
                        });
                        allocated.add(number);
                    }
                    return allocated;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "All concurrent writers should be ready.");
            start.countDown();
            List<String> allocated = new ArrayList<>();
            for (Future<List<String>> task : tasks) allocated.addAll(task.get(45, TimeUnit.SECONDS));

            assertEquals(workers * allocationsPerWorker, allocated.size());
            assertEquals(allocated.size(), allocated.stream().distinct().count());
            Collections.sort(allocated);
            for (int i = 0; i < allocated.size(); i++) {
                assertEquals(String.format("MPR-2026-%06d", i + 1), allocated.get(i));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void separatesTypesAndStartsANewSequenceAtTheYearBoundary() {
        Farm farm = testFarm();
        assertEquals("INV-2026-000001", allocate(farm, TransactionNumberType.INV, LocalDate.of(2026, 12, 31)));
        assertEquals("INV-2027-000001", allocate(farm, TransactionNumberType.INV, LocalDate.of(2027, 1, 1)));
        assertEquals("RCP-2026-000001", allocate(farm, TransactionNumberType.RCP, LocalDate.of(2026, 12, 31)));
        assertEquals("PRC-2026-000001", allocate(farm, TransactionNumberType.PRC, LocalDate.of(2026, 12, 31)));
    }

    @Test
    void deletedTransactionNumberIsNeverReusedAndDatabaseRejectsDuplicates() {
        Farm farm = testFarm();
        AppUser user = users.findByUsername("transaction-number-admin").orElseThrow();
        LocalDate date = LocalDate.of(2026, 8, 1);
        String issued = allocate(farm, TransactionNumberType.MST, date);
        var firstUuid = new TransactionTemplate(transactionManager).execute(status -> {
            MilkStockTransaction row = stockRow(farm, user, issued);
            return stockTransactions.saveAndFlush(row).getUuid();
        });
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> stockTransactions.deleteById(firstUuid));

        assertEquals("MST-2026-000002", allocate(farm, TransactionNumberType.MST, date));

        String duplicate = "MST-2026-009999";
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                stockTransactions.saveAndFlush(stockRow(farm, user, duplicate)));
        assertThrows(DataIntegrityViolationException.class, () -> new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> stockTransactions.saveAndFlush(stockRow(farm, user, duplicate))));
    }

    @Test
    void advancesASequencePastExistingNumbersWhenItsCounterWasNotSeeded() {
        Farm farm = testFarm();
        AppUser user = users.findByUsername("transaction-number-admin").orElseThrow();
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                stockTransactions.saveAndFlush(stockRow(farm, user, "MST-1999-000007")));

        assertEquals("MST-1999-000008", allocate(farm, TransactionNumberType.MST, LocalDate.of(1999, 6, 15)));
    }

    @Test
    void advancesReceiptSequencePastAnExistingSubscriptionPayment() {
        Farm farm = testFarm();
        AppUser user = users.findByUsername("transaction-number-admin").orElseThrow();
        LocalDate paymentDate = LocalDate.of(1999, 9, 15);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Customer customer = new Customer();
            customer.setFarm(farm);
            customer.setName("Receipt Sequence Test");
            customer.setType(CustomerType.HOTEL);
            customer.setStartDate(paymentDate);
            customer = customers.saveAndFlush(customer);

            CustomerPayment payment = new CustomerPayment();
            payment.setFarm(farm);
            payment.setCustomer(customer);
            payment.setPaymentDate(paymentDate);
            payment.setAmount(BigDecimal.ONE);
            payment.setMethod(PaymentMethod.CASH);
            payment.setReceivedBy(user);
            payment.setTransactionNumber("RCP-1999-000009");
            customerPayments.saveAndFlush(payment);
        });

        assertEquals("RCP-1999-000010", allocate(farm, TransactionNumberType.RCP, paymentDate));
    }

    private Farm testFarm() {
        return farms.findFirstByNameIgnoreCase("Transaction Number Test Farm").orElseThrow();
    }

    private String allocate(Farm farm, TransactionNumberType type, LocalDate date) {
        return new TransactionTemplate(transactionManager).execute(status -> numbers.next(farm, type, date));
    }

    private MilkStockTransaction stockRow(Farm farm, AppUser user, String number) {
        MilkStockTransaction row = new MilkStockTransaction();
        row.setFarm(farm);
        row.setRecordedBy(user);
        row.setTransactionNumber(number);
        row.setType(MilkStockTransactionType.CORRECTION);
        row.setQuantityChange(BigDecimal.ONE);
        return row;
    }
}
