package com.carddemo.batch.io;

import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.repository.CustomerRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Migrated COBOL batch program {@code CBCUS01C.cbl} (JCL {@code READCUST.jcl}).
 * Reads {@code CUSTFILE} sequentially by {@code CUST-ID} and formats 500-byte {@code CVCUS01Y} records.
 */
@Service
public class CustomerBatchReaderService {

    public static final int CUSTOMER_RECLEN = 500;

    private final CustomerRepository customerRepository;

    public CustomerBatchReaderService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public record CustomerReadResult(
            int recordsRead,
            List<Customer> customers,
            List<String> formattedRecords,
            List<String> displayLines
    ) {
    }

    public CustomerReadResult execute() {
        List<Customer> customers = customerRepository.findAll(Sort.by(Sort.Direction.ASC, "custId"));
        List<String> formattedRecords = new ArrayList<>(customers.size());
        List<String> displayLines = new ArrayList<>(customers.size() + 2);

        displayLines.add("START OF EXECUTION OF PROGRAM CBCUS01C");
        for (Customer customer : customers) {
            String rec = CobolFormatUtil.formatCustomerRecord(customer);
            formattedRecords.add(rec);
            displayLines.add(rec);
        }
        displayLines.add("END OF EXECUTION OF PROGRAM CBCUS01C");

        return new CustomerReadResult(
                customers.size(),
                List.copyOf(customers),
                List.copyOf(formattedRecords),
                List.copyOf(displayLines)
        );
    }
}
