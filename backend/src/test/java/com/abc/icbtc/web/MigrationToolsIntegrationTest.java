package com.abc.icbtc.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abc.icbtc.service.AuthService;
import com.abc.icbtc.web.dto.LoginRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * schema compare (M8), migration code templates (M11),
 * demo-validation harness (M16 step 10) and document upload + feedback
 * (B2/M3). Runs on the default (H2) profile with the seeded demo data.
 * Each test runs in a transaction that rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MigrationToolsIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    private static final String LEGACY_SCHEMA = """
            {"name":"Legacy CUST","tables":[{"name":"CUST","fields":[
            {"name":"CUST_NO","type":"CHAR(10)","nullable":false},
            {"name":"CUST_NAME","type":"VARCHAR(100)","nullable":false},
            {"name":"ACCT_NO","type":"CHAR(12)","nullable":false},
            {"name":"BAL_AMT","type":"DECIMAL(15,2)","nullable":false},
            {"name":"ACCT_TYPE","type":"CHAR(2)","nullable":true},
            {"name":"CUST_DOB","type":"CHAR(8)","nullable":true},
            {"name":"CUSTOMER_ID","type":"BIGINT","nullable":false},
            {"name":"OLD_FLAG","type":"CHAR(1)","nullable":true},
            {"name":"CUST_TAX_ID","type":"CHAR(20)","nullable":false}]}]}""";

    private static final String MODERN_SCHEMA = """
            {"name":"Modern Core","tables":[
            {"name":"customers","fields":[
            {"name":"customerId","type":"BIGINT","nullable":false},
            {"name":"customerName","type":"VARCHAR(80)","nullable":false},
            {"name":"dateOfBirth","type":"DATE","nullable":true}]},
            {"name":"accounts","fields":[
            {"name":"accountNumber","type":"VARCHAR(20)","nullable":false},
            {"name":"ledgerBalance","type":"DECIMAL(19,2)","nullable":false},
            {"name":"accountType","type":"VARCHAR(20)","nullable":false},
            {"name":"currency","type":"VARCHAR(3)","nullable":false}]}]}""";

    private static final String LEGACY_SQL = """
            CREATE TABLE CUST (
                CUST_NO CHAR(10) NOT NULL,
                CUST_NAME VARCHAR(100) NOT NULL,
                BAL_AMT DECIMAL(15,2) NOT NULL,
                ACCT_TYPE CHAR(2),
                PRIMARY KEY (CUST_NO)
            );
            CREATE TABLE ACCT (
                ACCT_NO CHAR(12) NOT NULL,
                BAL_AMT DECIMAL(15,2) NOT NULL
            );""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken() {
        return authService.login(new LoginRequest("admin@abcbank.demo", demoPassword)).token();
    }

    private String auth(String token) {
        return "Bearer " + token;
    }

    // ------------------------------------------------------------ M8 schema

    @Test
    void parseSqlSchemaReturnsTablesAndFields() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "legacy.sql",
                "application/sql", LEGACY_SQL.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/schemas/parse").file(file)
                        .header("Authorization", auth(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("legacy"))
                .andExpect(jsonPath("$.tables", hasSize(2)))
                .andExpect(jsonPath("$.tables[0].name").value("CUST"))
                .andExpect(jsonPath("$.tables[0].fields", hasSize(4)))
                .andExpect(jsonPath("$.tables[0].fields[0].name").value("CUST_NO"))
                .andExpect(jsonPath("$.tables[0].fields[0].type").value("CHAR(10)"))
                .andExpect(jsonPath("$.tables[0].fields[0].nullable").value(false))
                .andExpect(jsonPath("$.tables[0].fields[3].nullable").value(true));
    }

    @Test
    void parseJsonSchemaReturnsSameShape() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "modern.json",
                "application/json", MODERN_SCHEMA.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/schemas/parse").file(file)
                        .header("Authorization", auth(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Modern Core"))
                .andExpect(jsonPath("$.tables", hasSize(2)))
                .andExpect(jsonPath("$.tables[1].fields[0].name").value("accountNumber"));
    }

    @Test
    void compareDemoSchemasFindsRenamesMismatchesAndMissing() throws Exception {
        String token = adminToken();
        String body = "{\"legacySchema\":" + LEGACY_SCHEMA
                + ",\"modernSchema\":" + MODERN_SCHEMA + "}";
        MvcResult result = mockMvc.perform(post("/api/v1/schemas/compare")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.legacyName").value("Legacy CUST"))
                .andExpect(jsonPath("$.modernName").value("Modern Core"))
                .andExpect(jsonPath("$.fieldComparisons", hasSize(10)))
                .andExpect(jsonPath("$.missingFields", hasSize(2)))
                .andExpect(jsonPath("$.mandatoryFieldsMissing", hasSize(1)))
                .andExpect(jsonPath("$.mandatoryFieldsMissing[0]").value("CUST_TAX_ID"))
                .andExpect(jsonPath("$.duplicateCandidates", hasSize(1)))
                .andExpect(jsonPath("$.duplicateCandidates[0]").value("customerId"))
                .andExpect(jsonPath("$.summary", containsString("9 legacy fields")))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        boolean renamedCustNo = false;
        boolean exactCustomerId = false;
        boolean missingInLegacyCurrency = false;
        for (JsonNode c : json.get("fieldComparisons")) {
            if ("CUST_NO".equals(c.path("legacyField").asText())
                    && "RENAMED".equals(c.path("matchType").asText())
                    && "customerId".equals(c.path("modernField").asText())) {
                renamedCustNo = true;
            }
            if ("CUSTOMER_ID".equals(c.path("legacyField").asText())
                    && "EXACT".equals(c.path("matchType").asText())) {
                exactCustomerId = true;
            }
            if (c.path("legacyField").isNull()
                    && "currency".equals(c.path("modernField").asText())
                    && "MISSING_IN_LEGACY".equals(c.path("matchType").asText())) {
                missingInLegacyCurrency = true;
            }
        }
        assert renamedCustNo : "CUST_NO should be RENAMED to customerId";
        assert exactCustomerId : "CUSTOMER_ID should be EXACT";
        assert missingInLegacyCurrency : "currency should be MISSING_IN_LEGACY";
        assert json.get("incompatibleTypes").size() == 4
                : "expected 4 incompatible types, got " + json.get("incompatibleTypes");
        assert json.get("dataQualityIssues").size() >= 1
                : "expected a VARCHAR length-shrink data quality issue";

        long id = json.get("id").asLong();
        mockMvc.perform(get("/api/v1/schemas/comparisons/" + id)
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        mockMvc.perform(get("/api/v1/schemas/comparisons")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void compareWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/schemas/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"legacySchema\":" + LEGACY_SCHEMA
                                + ",\"modernSchema\":" + MODERN_SCHEMA + "}"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------- M11 templates

    @Test
    void templatesFromAllMappingsThenFromApprovedOnly() throws Exception {
        String token = adminToken();
        mockMvc.perform(post("/api/v1/agents/data-migration/run")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Savings Account\"}"))
                .andExpect(status().isCreated());

        MvcResult first = mockMvc.perform(post("/api/v1/migration/code-templates")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Savings Account\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationName").value("Savings Account"))
                .andExpect(jsonPath("$.mappingCount").value(6))
                .andExpect(jsonPath("$.usedApprovedOnly").value(false))
                .andExpect(jsonPath("$.sqlTemplate", containsString("INSERT INTO")))
                .andExpect(jsonPath("$.sqlTemplate",
                        containsString("Generated template — review before use")))
                .andExpect(jsonPath("$.sqlTemplate", containsString("/ 100")))
                .andExpect(jsonPath("$.javaMappingClass",
                        containsString("SavingsAccountFieldMapper")))
                .andExpect(jsonPath("$.javaMappingClass",
                        containsString("map(Map<String, Object> legacyRow)")))
                .andExpect(jsonPath("$.javaMappingClass",
                        containsString("Generated template — review before use")))
                .andExpect(jsonPath("$.validationRules", hasSize(10)))
                .andExpect(jsonPath("$.reconciliationReport",
                        containsString("Generated template — review before use")))
                .andReturn();
        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsString());
        assert firstJson.get("validationRules").toString().contains("balance must be >= 0");

        // Approve every mapping (Savings Account is MEDIUM risk: 1 approver).
        MvcResult mappings = mockMvc.perform(get("/api/v1/migration/mappings")
                        .param("applicationName", "Savings Account")
                        .param("size", "100")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode m : objectMapper.readTree(mappings.getResponse().getContentAsString())
                .get("content")) {
            mockMvc.perform(post("/api/v1/migration/mappings/" + m.get("id").asLong() + "/approve")
                            .header("Authorization", auth(token)))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/migration/code-templates")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Savings Account\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usedApprovedOnly").value(true))
                .andExpect(jsonPath("$.mappingCount").value(6));

        mockMvc.perform(get("/api/v1/migration/code-templates/Savings Account")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usedApprovedOnly").value(true));

        mockMvc.perform(get("/api/v1/migration/code-templates/No Such App")
                        .header("Authorization", auth(token)))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------- M16 step 10 validations

    @Test
    void validationRunExecutesPaymentEngineCasesAndRollsBack() throws Exception {
        String token = adminToken();
        mockMvc.perform(post("/api/v1/agents/testing/run")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Payment Engine\"}"))
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(post("/api/v1/validations/run")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Payment Engine\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationName").value("Payment Engine"))
                //  + the testing suite grew
                // from 8 to 18 cases with the 10-case overdraft suite. 16 pass:
                // the 8 original cases plus 8 overdraft scenarios the harness
                // executes for real (insufficient funds, sufficient funds,
                // zero/negative amounts via Bean Validation, duplicate
                // submission, invalid account, network-failure reconciliation
                // invariant, timeout exactly-once). 2 fail honestly: the retry
                // case executes and confirms the double-post defect (the API
                // has no idempotency key), and the concurrent-withdrawals case
                // has no executable mapping — two simultaneous transactions
                // would commit outside the harness's rollback transaction.
                .andExpect(jsonPath("$.totalCount").value(18))
                .andExpect(jsonPath("$.passedCount").value(16))
                .andExpect(jsonPath("$.failedCount").value(2))
                .andExpect(jsonPath("$.results", hasSize(18)))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        int passed = 0;
        int failed = 0;
        boolean retryDefectSeen = false;
        boolean concurrentNoMappingSeen = false;
        for (JsonNode r : json.get("results")) {
            if (r.get("passed").asBoolean()) {
                passed++;
            } else {
                failed++;
                String name = r.get("name").asText();
                String detail = r.get("detail").asText();
                if (name.contains("retry after a timeout")) {
                    retryDefectSeen = detail.contains("double-post");
                    assert retryDefectSeen
                            : "retry failure should document the double-post defect: " + r;
                } else if (name.contains("concurrent")) {
                    concurrentNoMappingSeen = detail.contains("No executable mapping for this case");
                    assert concurrentNoMappingSeen
                            : "concurrent failure should carry the no-mapping detail: " + r;
                } else {
                    assert false : "unexpected failed case: " + r;
                }
            }
        }
        assert passed == 16 : "expected 16 passed, got " + passed;
        assert failed == 2 : "expected 2 failed, got " + failed;
        assert retryDefectSeen : "retry double-post defect case not found among failures";
        assert concurrentNoMappingSeen : "concurrent no-mapping case not found among failures";

        // The deposit writes were rolled back: the seeded balance is unchanged.
        mockMvc.perform(get("/api/v1/accounts/1")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(18420.55));

        long runId = json.get("id").asLong();
        mockMvc.perform(get("/api/v1/validations/runs/" + runId)
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passedCount").value(16));
        mockMvc.perform(get("/api/v1/validations/runs")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void validationRunForUnknownApplicationIsNotFound() throws Exception {
        mockMvc.perform(post("/api/v1/validations/run")
                        .header("Authorization", auth(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"No Such App\"}"))
                .andExpect(status().isNotFound());
    }

    // --------------------------------------- B2/M3 upload and feedback

    @Test
    void uploadTxtDocumentThenAskAboutIt() throws Exception {
        String token = adminToken();
        String content = "The Zorblax Facility lets ABC Bank customers borrow up to 9,999 "
                + "US dollars automatically when their current account balance falls below zero. "
                + "The Zorblax Facility charges interest at 11.1 percent per year on the "
                + "overdrawn amount, calculated daily.";
        MockMultipartFile file = new MockMultipartFile("file", "zorblax-guide.txt",
                "text/plain", content.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/knowledge/documents/upload").file(file)
                        .header("Authorization", auth(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("zorblax-guide"))
                .andExpect(jsonPath("$.source", containsString("zorblax-guide.txt")));

        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How does the Zorblax Facility work?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.askId", notNullValue()))
                .andExpect(jsonPath("$.citations[0].documentTitle", containsString("zorblax")));
    }

    @Test
    void uploadPdfDocumentIsExtractedAndIndexed() throws Exception {
        String token = adminToken();
        byte[] pdf = pdfBytes("The Quibbler savings bonus rate is 7.77 percent per year "
                + "for ABC Bank customers who keep a balance above 10,000 dollars.");
        MockMultipartFile file = new MockMultipartFile("file", "quibbler.pdf",
                "application/pdf", pdf);
        MvcResult result = mockMvc.perform(multipart("/api/v1/knowledge/documents/upload")
                        .file(file)
                        .param("title", "Quibbler Savings Bonus")
                        .header("Authorization", auth(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Quibbler Savings Bonus"))
                .andExpect(jsonPath("$.content", containsString("Quibbler")))
                .andReturn();
        assert objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content").asText().contains("7.77");

        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the Quibbler savings bonus rate?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.citations[0].documentTitle",
                        containsString("Quibbler")));
    }

    @Test
    void uploadUnsupportedTypeIsBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "image.png",
                "image/png", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/v1/knowledge/documents/upload").file(file)
                        .header("Authorization", auth(adminToken())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void feedbackRoundTrip() throws Exception {
        String token = adminToken();
        MvcResult ask = mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the interest rate on the ABC Bank savings account?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.askId", notNullValue()))
                .andReturn();
        long askId = objectMapper.readTree(ask.getResponse().getContentAsString())
                .get("askId").asLong();

        mockMvc.perform(post("/api/v1/knowledge/feedback")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"askId\":" + askId
                                + ",\"helpful\":true,\"comment\":\"Answered with the right rate.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.askId").value(askId))
                .andExpect(jsonPath("$.helpful").value(true))
                .andExpect(jsonPath("$.givenBy").value("admin@abcbank.demo"));

        mockMvc.perform(get("/api/v1/knowledge/feedback")
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].comment")
                        .value("Answered with the right rate."));

        mockMvc.perform(post("/api/v1/knowledge/feedback")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"askId\":999999,\"helpful\":false}"))
                .andExpect(status().isNotFound());
    }

    private byte[] pdfBytes(String text) throws Exception {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText(text);
                stream.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
