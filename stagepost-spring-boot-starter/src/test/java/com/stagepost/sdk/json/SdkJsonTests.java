package com.stagepost.sdk.json;

import java.math.BigDecimal;
import java.util.Map;

import com.stagepost.api.event.DeliverEvent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Numbers in a record stay exact on the way to the team's class.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class SdkJsonTests {

	private final SdkJson json = new SdkJson(JsonMapper.builder().build());

	@Test
	void readsTheLongestNumbersStagePostAllows() {
		String fraction = "-" + "9".repeat(500) + "." + "9".repeat(500);
		String whole = "-" + "9".repeat(1000);
		assertThat(deliver(fraction).amount()).isEqualTo(new BigDecimal(fraction));
		assertThat(deliver(whole).amount()).isEqualTo(new BigDecimal(whole));
	}

	@Test
	void keepsZerosAfterTheDecimalPoint() {
		assertThat(deliver("100.00").amount()).isEqualTo(new BigDecimal("100.00"));
		assertThat(this.json.writeText(this.json.toMap(new Loan(new BigDecimal("100.00")))))
			.isEqualTo("{\"amount\":100.00}");
	}

	private Loan deliver(String amount) {
		DeliverEvent event = this.json.read(this.json.readTree("""
				{"type":"DELIVER","instanceId":"0c9a7c1e-52b4-4f0e-8c55-3f7d6a1b9e24","attempt":1,
				 "workflow":"loan","data":{"amount":%s}}""".formatted(amount)), DeliverEvent.class);
		Map<String, Object> data = event.data();
		return (Loan) this.json.fromMap(data, Loan.class);
	}

	record Loan(BigDecimal amount) {
	}

}
