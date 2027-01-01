package com.steel.product.application.company;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.steel.product.application.config.CompanyConfig;
import com.steel.product.application.dao.PackingItemRepository;
import com.steel.product.application.dao.StatusRepository;
import com.steel.product.application.dao.PartyDetailsRepository;
import com.steel.product.application.entity.*;

/** company_id on save, update and fetch, through the real repositories and a fake database. */
@SpringBootTest(classes = CompanyIdTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
		"spring.jpa.properties.hibernate.temp.use_jdbc_metadata_defaults=false", "spring.cloud.bootstrap.enabled=false", "spring.jpa.show-sql=false" })
class CompanyIdTest {

	static final RecordingDataSource DB = new RecordingDataSource();

	@AutoConfigurationPackage(basePackages = "com.steel.product")
	@ImportAutoConfiguration({ HibernateJpaAutoConfiguration.class, JdbcTemplateAutoConfiguration.class, TransactionAutoConfiguration.class })
	@Import({ CompanyConfig.class, CurrentCompany.class })
	static class Config {
		@Bean
		DataSource dataSource() {
			return DB.dataSource();
		}
	}

	@Autowired
	PackingItemRepository items;
	@Autowired
	StatusRepository statuses;
	@Autowired
	PartyDetailsRepository parties;

	@BeforeEach
	void login() {
		DB.executed.clear();
		DB.rowExists = false;
		user(7);
	}

	@AfterEach
	void logout() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void newRecordGetsTheUsersCompanyNotTheRequestsCompany() {
		items.save(item(null, 99));
		assertEquals(7, written("insert into packing_item"));
	}

	@Test
	void updateKeepsTheSavedCompany() {
		saved(7);
		items.save(item(5, null));
		assertEquals(7, written("update packing_item"));
	}

	@Test
	void userWithoutCompanyDoesNotClearTheSavedCompany() {
		saved(8);
		user(null);
		items.save(item(5, null));
		assertEquals(8, written("update packing_item"));
	}

	@Test
	void updateGivesARecordWithoutCompanyTheUsersCompany() {
		saved(null);
		items.save(item(5, null));
		assertEquals(7, written("update packing_item"));
	}

	@Test
	void sharedListRowsStaySharedOnUpdate() {
		saved(null);
		Status status = new Status();
		status.setStatusId(2);
		status.setStatusName("WIP");
		statuses.save(status);
		assertNull(written("update product_status"));
	}

	@Test
	void anotherCompanysRecordCannotBeReadUpdatedOrDeleted() {
		saved(8);
		assertFalse(items.findById(5).isPresent());
		assertTrue(assertThrows(RuntimeException.class, () -> items.save(item(5, 7))).getMessage().contains("Did not find"));
		assertThrows(RuntimeException.class, () -> items.deleteById(5));
		assertTrue(DB.executed.stream().noneMatch(s -> s.text.startsWith("update") || s.text.startsWith("delete")));
	}

	@Test
	void findAllIsLimitedToTheCompanyOnlyWhenTheUserHasOne() {
		items.findAll();
		assertTrue(last().text.contains("company_id is null or") && last().params.containsValue(7) || last().text.contains("company_id=7"), last().toString());
		user(null);
		items.findAll();
		assertFalse(last().text.contains("where"), last().toString());
		SecurityContextHolder.clearContext();
		items.findAll();
		assertFalse(last().text.contains("where"), last().toString());
	}

	@Test
	void partyTagLinksGetTheCompany() {
		Party party = new Party();
		party.setPartyName("x");
		PacketClassification tag = new PacketClassification();
		tag.setClassificationName("t");
		party.getPacketClassificationTags().add(tag);
		EndUserTagsEntity eu = new EndUserTagsEntity();
		eu.setTagName("e");
		party.getEndUserTags().add(eu);
		parties.save(party);
		List<String> sql = DB.executed.stream().map(s -> s.toString()).filter(t -> t.contains("_party")).collect(Collectors.toList());
		assertEquals(7, written("insert into product_tblpartydetails"));
		assertEquals(2, sql.stream().filter(t -> t.contains("p.company_id") && t.contains("{1=55, 2=55}")).count());
	}

	@Test
	void companyIsNotSentInResponses() throws Exception {
		Status status = new Status();
		status.setStatusName("WIP");
		status.setCompanyId(7);
		com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
		assertTrue(json.writeValueAsString(status).contains("WIP"));
		assertFalse(json.writeValueAsString(status).contains("companyId"));
		assertFalse(json.writeValueAsString(item(5, 7)).contains("companyId"));
	}

	private static PackingItemEntity item(Integer id, Integer companyId) {
		PackingItemEntity item = new PackingItemEntity();
		item.setItemId(id);
		item.setPackingItemId("P");
		item.setCompanyId(companyId);
		return item;
	}

	private static void user(Integer company) {
		DB.userCompany = company;
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", ""));
	}

	private static void saved(Integer company) {
		DB.rowExists = true;
		DB.savedCompany = company;
	}

	private static RecordingDataSource.Sql last() {
		return DB.executed.get(DB.executed.size() - 1);
	}

	/** Value written to company_id by the statement that starts with the given text. */
	static Object written(String start) {
		RecordingDataSource.Sql sql = DB.executed.stream().filter(s -> s.text.startsWith(start)).findFirst()
				.orElseThrow(() -> new AssertionError(start + " not in " + DB.executed));
		String columns = start.startsWith("insert") ? sql.text.substring(sql.text.indexOf('(') + 1, sql.text.indexOf(')'))
				: sql.text.substring(sql.text.indexOf(" set ") + 5, sql.text.lastIndexOf(" where "));
		String[] names = columns.split(",");
		for (int i = 0; i < names.length; i++) {
			if (names[i].trim().replace("=?", "").equals("company_id")) {
				return sql.params.get(i + 1);
			}
		}
		throw new AssertionError("no company_id in " + sql);
	}
}
