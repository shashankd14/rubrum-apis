package com.steel.product.application.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.steel.product.application.dao.PartyDetailsRepository;
import com.steel.product.application.entity.Party;

@Component
public class ReportsEmailScheduler {

	static Logger logger = LoggerFactory.getLogger(ReportsEmailScheduler.class);

	@Autowired
	@Qualifier("apiEmailReports")
	public MailSender mailSender;

	@Value("${email.sendReportEmailRequired}")
	private boolean apiAlertRequired;

	@Value("${email.monthwise_summary_report_scheduler}")
	private boolean monthwiseSummaryReportScheduler;

	@Autowired
	PartyDetailsRepository partyRepo;
	
	@Autowired
	ReportsService reportsService;

	/** Each thread uses one DB connection: keep this below hikari maximumPoolSize (5) so the APIs still get connections. */
	@Value("${email.dailyReportThreads:3}")
	private int dailyReportThreads;

	private ThreadPoolTaskExecutor dailyMailExecutor;

	/** Parties whose daily mail is queued or running. */
	private final Set<Integer> dailyMailsInProgress = ConcurrentHashMap.newKeySet();

	@PostConstruct
	void startDailyMailExecutor() {
		// Own pool instead of @Async: @EnableAsync would also switch on the @Async methods in
		// AWSS3ServiceImpl, which return a String and would then return null to their callers.
		dailyMailExecutor = new ThreadPoolTaskExecutor();
		dailyMailExecutor.setCorePoolSize(dailyReportThreads);
		dailyMailExecutor.setMaxPoolSize(dailyReportThreads);
		dailyMailExecutor.setThreadNamePrefix("daily-mail-");
		dailyMailExecutor.initialize();
	}

	@PreDestroy
	void stopDailyMailExecutor() {
		dailyMailExecutor.shutdown();
	}

	@Scheduled(cron = "${email.reportScheduleTime}")
	public void sendNotificationAlert() {
		if (!apiAlertRequired) {
			return;
		}

		String strDate = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy")); // ✅ modern API
		logger.info("sendDailyNotificationAlert started — date={}", strDate);

		// ✅ filter eligible parties at DB level
		List<Party> partyList = partyRepo.findAllDailyReportParties();

		int queued = 0;
		for (Party party : partyList) {
			logger.info("Daily report started for — partyId={}, PartyName={}", party.getnPartyId(), party.getPartyName());
			//party.setEmail1("kanakadri32@gmail.com");
			//party.setEmail2("kanakadri32@gmail.com");
			//if(party.getnPartyId() == 36) {
				if (!StringUtils.hasText(party.getEmail1()) || !StringUtils.hasText(party.getDailyReportsList())) {
					continue;
				}
				// previous run for this party is still waiting or running: do not start it twice
				if (!dailyMailsInProgress.add(party.getnPartyId())) {
					logger.warn("Daily report skipped, previous run not finished — partyId={}, PartyName={}", party.getnPartyId(), party.getPartyName());
					continue;
				}
				try {
					dailyMailExecutor.execute(() -> sendDailyMail(party, strDate));
					queued++;
				} catch (RuntimeException e) {
					dailyMailsInProgress.remove(party.getnPartyId());
					logger.error("Failed to queue daily report — partyId={}", party.getnPartyId(), e);
				}
			//}
		}
		logger.info("sendNotificationAlert queued {} of {} parties", queued, partyList.size());
	}

	/** Runs on a dailyMailExecutor thread, so a party with slow queries does not hold up the others. */
	private void sendDailyMail(Party party, String strDate) {
		long start = System.currentTimeMillis();
		try {
			logger.info("Daily report started — partyId={}, PartyName={}", party.getnPartyId(), party.getPartyName());
			mailSender.sendMail(party, strDate);
		} catch (Exception e) {
			logger.error("Failed to send daily report — partyId={}, email={}", party.getnPartyId(), party.getEmail1(), e);
		} finally {
			dailyMailsInProgress.remove(party.getnPartyId());
			// sendMail logs its own success / failure; this shows which party is slow
			logger.info("Daily report finished — partyId={}, PartyName={}, took {} ms", party.getnPartyId(), party.getPartyName(), System.currentTimeMillis() - start);
		}
	}

	@Scheduled(cron = "${email.reportsMonthlyScheduleTime}")
	public void sendMonthlyNotifications() throws InterruptedException {
		if (apiAlertRequired) {
			logger.info("sendMonthlyNotifications apiAlertRequired == " + apiAlertRequired);
			LocalDate currentDate = LocalDate.now();
			LocalDate previousMonth = currentDate.minusMonths(1);
			Integer currentYear = currentDate.getYear();
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM");
			Integer month = Integer.parseInt(previousMonth.format(formatter));
			if(month==12) {
				 currentYear = currentYear-1;
			}
			//logger.info("currentYear  == " + currentYear+", month  == " + month);
			List<Party> partyList = partyRepo.findAllParties();
			for (Party party : partyList) {
				if (party.getEmail1() != null && party.getEmail1().length() > 0 && party.getMonthlyReportsList() != null && party.getMonthlyReportsList().length() > 0) {
					mailSender.sendMonthlyReportsMail(party, month, currentYear);
					Thread.sleep(200);
				}
			}
		}
	}

	@Scheduled(cron = "${email.monthwise_summary_report_ScheduleTime}")
	public void monthwiseSummaryReportScheduleTime() throws InterruptedException {
		if (monthwiseSummaryReportScheduler) {
			logger.info("monthwiseSummaryReportScheduleTime apiAlertRequired == " + apiAlertRequired);
			LocalDate currentDate = LocalDate.now();
			LocalDate previousMonth = currentDate.minusMonths(1);
			Integer currentYear = currentDate.getYear();
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM");
			Integer month = Integer.parseInt(previousMonth.format(formatter));
			if(month==12) {
				currentYear = currentYear - 1;
			}
			
			logger.info("currentYear  == " + currentYear + ", month  == " + month);
			List<Integer> partyIdList = new ArrayList<Integer>();
			partyIdList.add(36);
			partyIdList.add(37);
			partyIdList.add(38);
			partyIdList.add(39);
			
			reportsService.getMonthlySummaryReport(partyIdList, month, currentYear);
			
		}
	}

}