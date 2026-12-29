package tech.eyadsharkawy.ledgerlock.catalog;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CatalogApiTest {

  private static final String ADMIN_BILLERS_URL = "/api/v1/admin/billers";
  private static final String INQUIRIES_URL = "/api/v1/inquiries";
  private static final String AUTHORIZATION = "Authorization";

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;

  @Test
  void seededBillersAreListedWithTheirInputFields() throws Exception {
    String bearer = auth.bearer(UUID.randomUUID(), "CUSTOMER");
    mvc.perform(get("/api/v1/billers").header(AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].code", hasItems("ELECTROCO", "AQUACO", "TOPUPNET", "NETCO")));
    mvc.perform(get("/api/v1/billers/electroco/services").header(AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].fields[0].name").value("meterNumber"))
        .andExpect(jsonPath("$[0].minAmount").value(5.0))
        .andExpect(jsonPath("$[0].maxAmount").value(10000.0));
  }

  @Test
  void adminCanAddEditAndDisableABillerAndCustomersStopSeeingIt() throws Exception {
    String code = "TESTCO" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    String bearer = auth.bearer(UUID.randomUUID(), "ADMIN");

    mvc.perform(
            post(ADMIN_BILLERS_URL)
                .header(AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"" + code + "\",\"name\":\"Test Co\",\"protocol\":\"REST_JSON\"}"))
        .andExpect(status().isCreated());
    mvc.perform(
            post(ADMIN_BILLERS_URL)
                .header(AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"" + code + "\",\"name\":\"Again\",\"protocol\":\"REST_JSON\"}"))
        .andExpect(status().isBadRequest());

    mvc.perform(
            post(ADMIN_BILLERS_URL + "/" + code + "/services")
                .header(AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"GAS\",\"name\":\"Gas bill\",\"minAmount\":5,\"maxAmount\":3000,"
                        + "\"fields\":[{\"name\":\"contractNo\",\"label\":\"Contract number\","
                        + "\"pattern\":\"^[0-9]{8}$\",\"required\":true}]}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fields", hasSize(1)));
    mvc.perform(
            put(ADMIN_BILLERS_URL + "/" + code + "/services/GAS")
                .header(AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"GAS\",\"name\":\"Gas bill\",\"minAmount\":10,"
                        + "\"maxAmount\":2000}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.minAmount").value(10.0));

    mvc.perform(get("/api/v1/billers/" + code).header(AUTHORIZATION, bearer))
        .andExpect(status().isOk());
    mvc.perform(post(ADMIN_BILLERS_URL + "/" + code + "/disable").header(AUTHORIZATION, bearer))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/billers/" + code).header(AUTHORIZATION, bearer))
        .andExpect(status().isNotFound());
    mvc.perform(get(ADMIN_BILLERS_URL + "/" + code).header(AUTHORIZATION, bearer))
        .andExpect(jsonPath("$.active").value(false));
    mvc.perform(post(ADMIN_BILLERS_URL + "/" + code + "/enable").header(AUTHORIZATION, bearer))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/billers/" + code).header(AUTHORIZATION, bearer))
        .andExpect(status().isOk());
  }

  @Test
  void serviceWithMinAboveMaxIsRejected() throws Exception {
    mvc.perform(
            post(ADMIN_BILLERS_URL + "/ELECTROCO/services")
                .header(AUTHORIZATION, auth.bearer(UUID.randomUUID(), "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"BAD\",\"name\":\"Bad\",\"minAmount\":100,\"maxAmount\":10}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void inquiryWithAnInvalidMeterNumberListsTheError() throws Exception {
    mvc.perform(
            post(INQUIRIES_URL)
                .header(AUTHORIZATION, auth.bearer(UUID.randomUUID(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"billerCode\":\"ELECTROCO\",\"serviceCode\":\"ELECTRICITY\","
                        + "\"fields\":{\"meterNumber\":\"abc\"}}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0]").value("meterNumber has an invalid format"));
  }

  @Test
  void netcoHasNoLiveInquiry() throws Exception {
    mvc.perform(
            post(INQUIRIES_URL)
                .header(AUTHORIZATION, auth.bearer(UUID.randomUUID(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"billerCode\":\"NETCO\",\"serviceCode\":\"INTERNET\","
                        + "\"fields\":{\"accountNumber\":\"12345678\"}}"))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.errorCode").value("INQUIRY_NOT_SUPPORTED"));
  }

  @Test
  void unknownBillerIsNotFound() throws Exception {
    mvc.perform(
            post(INQUIRIES_URL)
                .header(AUTHORIZATION, auth.bearer(UUID.randomUUID(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"GHOST\",\"serviceCode\":\"X\",\"fields\":{}}"))
        .andExpect(status().isNotFound());
  }
}
