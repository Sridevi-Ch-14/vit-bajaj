package com.example.bajaj_finserv_qualifier.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
@Service
public class QualifierWorkflowService implements CommandLineRunner {

private static final Logger logger = LoggerFactory.getLogger(QualifierWorkflowService.class);

// API endpoints from the instructions
private static final String GENERATE_WEBHOOK_URL = "https://bfhldevapigw.healthrx.co.in/hiring/generateWebhook/JAVA";
private static final String SUBMIT_SOLUTION_URL = "https://bfhldevapigw.healthrx.co.in/hiring/testWebhook/JAVA";

private final RestTemplate restTemplate;
private final DataSource dataSource;

@Value("${app.name}")
private String name;
@Value("${app.regNo}")
private String regNo;
@Value("${app.email}")
private String email;

public QualifierWorkflowService(RestTemplate restTemplate, DataSource dataSource) {
    this.restTemplate = restTemplate;
    this.dataSource = dataSource;
}

@Override
public void run(String... args) throws Exception {
    logger.info("--- Starting Bajaj Finserv Health Qualifier Workflow ---");
    try {
        // 1. Send POST request to generate webhook and get the token
        String accessToken = generateWebhookAndGetToken();

        if (accessToken != null) {
            // 2. Solve the SQL problem
            String finalQuery = solveSqlProblem();

            // 3. Send the solution to the webhook URL
            submitSolution(accessToken, finalQuery);
        }
    } catch (Exception e) {
        logger.error("!!! Workflow failed with an error.", e);
    }
}

private String generateWebhookAndGetToken() throws Exception {
    logger.info("[Step 1/3] Sending POST request to generate webhook...");
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);

    Map<String, String> requestBody = new HashMap<>();
    requestBody.put("name", name);
    requestBody.put("regNo", regNo);
    requestBody.put("email", email);

    HttpEntity<Map<String, String>> requestEntity = new HttpEntity<>(requestBody, headers);
    String response = restTemplate.postForObject(GENERATE_WEBHOOK_URL, requestEntity, String.class);
    logger.info("API Response received: {}", response);

    // Parse the JSON response to get the 'accessToken'
    ObjectMapper mapper = new ObjectMapper();
    JsonNode root = mapper.readTree(response);
    String token = root.path("accessToken").asText();

    logger.info("Successfully extracted accessToken.");
    return token;
}

private String solveSqlProblem() throws Exception {
    logger.info("[Step 2/3] Preparing database and constructing SQL solution...");
    setupAndPopulateDatabase();

    // This is the SQL query that solves the given problem.
    String sqlQuery =
        "WITH EmployeeDetails AS (\n" +
        "    SELECT \n" +
        "        e.EMP_ID, \n" +
        "        e.FIRST_NAME, \n" +
        "        e.LAST_NAME, \n" +
        "        e.DOB, \n" +
        "        d.DEPARTMENT_ID, \n" +
        "        d.DEPARTMENT_NAME\n" +
        "    FROM EMPLOYEE e\n" +
        "    JOIN DEPARTMENT d ON e.DEPARTMENT = d.DEPARTMENT_ID\n" +
        ")\n" +
        "SELECT \n" +
        "    e1.EMP_ID, \n" +
        "    e1.FIRST_NAME, \n" +
        "    e1.LAST_NAME, \n" +
        "    e1.DEPARTMENT_NAME, \n" +
        "    (SELECT COUNT(e2.EMP_ID) \n" +
        "     FROM EmployeeDetails e2 \n" +
        "     WHERE e2.DEPARTMENT_ID = e1.DEPARTMENT_ID AND e2.DOB > e1.DOB) AS YOUNGER_EMPLOYEES_COUNT\n" +
        "FROM EmployeeDetails e1\n" +
        "ORDER BY e1.EMP_ID DESC;";

    logger.info("SQL query constructed successfully.");
    return sqlQuery;
}

private void submitSolution(String accessToken, String finalQuery) {
    logger.info("[Step 3/3] Sending the final SQL query to the submission URL...");
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setBearerAuth(accessToken); // Use the token as a JWT Bearer token

    Map<String, String> requestBody = new HashMap<>();
    requestBody.put("finalQuery", finalQuery);

    HttpEntity<Map<String, String>> requestEntity = new HttpEntity<>(requestBody, headers);
    String response = restTemplate.postForObject(SUBMIT_SOLUTION_URL, requestEntity, String.class);

    logger.info("Submission Response: {}", response);
    logger.info("--- Workflow Completed Successfully ---");
}

private void setupAndPopulateDatabase() throws Exception {
    try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
        logger.info("Setting up in-memory H2 database schema and data...");

        // Drop tables to ensure a clean state for every run
        stmt.execute("DROP TABLE IF EXISTS PAYMENTS;");
        stmt.execute("DROP TABLE IF EXISTS EMPLOYEE;");
        stmt.execute("DROP TABLE IF EXISTS DEPARTMENT;");

        // Create the necessary tables
        stmt.execute("CREATE TABLE DEPARTMENT (DEPARTMENT_ID INT PRIMARY KEY, DEPARTMENT_NAME VARCHAR(255));");
        stmt.execute("CREATE TABLE EMPLOYEE (EMP_ID INT PRIMARY KEY, FIRST_NAME VARCHAR(255), LAST_NAME VARCHAR(255), DOB DATE, GENDER VARCHAR(10), DEPARTMENT INT, FOREIGN KEY (DEPARTMENT) REFERENCES DEPARTMENT(DEPARTMENT_ID));");
        stmt.execute("CREATE TABLE PAYMENTS (PAYMENT_ID INT PRIMARY KEY, EMP_ID INT, AMOUNT DECIMAL(10, 2), PAYMENT_TIME TIMESTAMP, FOREIGN KEY (EMP_ID) REFERENCES EMPLOYEE(EMP_ID));");

        // Insert data from the problem description
        stmt.execute("INSERT INTO DEPARTMENT VALUES (1, 'HR'), (2, 'Finance'), (3, 'Engineering'), (4, 'Sales'), (5, 'Marketing'), (6, 'IT');");
        stmt.execute("INSERT INTO EMPLOYEE VALUES (1, 'John', 'Williams', '1980-05-15', 'Male', 3), (2, 'Sarah', 'Johnson', '1990-07-20', 'Female', 2), (3, 'Michael', 'Smith', '1985-02-10', 'Male', 3), (4, 'Emily', 'Brown', '1992-11-30', 'Female', 4), (5, 'David', 'Jones', '1988-09-05', 'Male', 5), (6, 'Olivia', 'Davis', '1995-04-12', 'Female', 1), (7, 'James', 'Wilson', '1983-03-25', 'Male', 6), (8, 'Sophia', 'Anderson', '1991-08-17', 'Female', 4), (9, 'Liam', 'Miller', '1979-12-01', 'Male', 1), (10, 'Emma', 'Taylor', '1993-06-28', 'Female', 5);");
        stmt.execute("INSERT INTO PAYMENTS VALUES (1, 2, 65784.00, '2025-01-01 13:44:12.824'), (2, 4, 62736.00, '2025-01-06 18:36:37.892'), (3, 1, 69437.00, '2025-01-01 10:19:21.563'), (4, 3, 67183.00, '2025-01-02 17:21:57.341'), (5, 2, 66273.00, '2025-02-01 11:49:15.764'), (6, 5, 71475.00, '2025-01-01 07:24:14.453'), (7, 1, 70837.00, '2025-02-03 19:11:31.553'), (8, 6, 69628.00, '2025-01-02 10:41:15.113'), (9, 4, 71876.00, '2025-02-01 12:16:47.807'), (10, 3, 70098.00, '2025-02-03 10:11:17.341'), (11, 6, 67827.00, '2025-02-02 19:21:27.753'), (12, 5, 69871.00, '2025-02-05 17:54:17.453'), (13, 2, 72984.00, '2025-03-05 09:37:35.974'), (14, 1, 67982.00, '2025-03-01 06:09:51.983'), (15, 6, 70198.00, '2025-03-02 10:34:35.753'), (16, 4, 74998.00, '2025-03-02 09:27:26.162');");

        logger.info("Database setup and data population complete.");
    }
}
}