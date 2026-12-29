package com.stagepost.server.page;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.instance.ActionRequest;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.server.delivery.DeliveryService;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.instance.InstanceForCaller;
import com.stagepost.server.instance.InstanceQueryService;
import com.stagepost.server.instance.MoveService;
import com.stagepost.server.security.CurrentCaller;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The page of one record, and what a person does there. A refusal shows the page again with the reason
 * and what the person typed.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Controller
@RequestMapping("/records/{id}")
class RecordController {

	/** In front of the names of the inputs, so that no field can be mistaken for another parameter. */
	private static final String FIELD = "field.";

	private final InstanceQueryService queries;

	private final MoveService moves;

	private final DeliveryService deliveries;

	private final CurrentCaller caller;

	RecordController(InstanceQueryService queries, MoveService moves, DeliveryService deliveries,
			CurrentCaller caller) {
		this.queries = queries;
		this.moves = moves;
		this.deliveries = deliveries;
		this.caller = caller;
	}

	@GetMapping
	String show(@PathVariable UUID id, Model model) {
		return show(id, null, model);
	}

	@PostMapping("/act")
	String act(@PathVariable UUID id, @RequestParam int visit, @RequestParam int revision, @RequestParam String action,
			@RequestParam(required = false) String comment, @RequestParam Map<String, String> parameters, Model model,
			HttpServletResponse response, RedirectAttributes next) {
		Map<String, String> fields = new HashMap<>();
		parameters.forEach((name, value) -> {
			if (name.startsWith(FIELD)) {
				fields.put(name.substring(FIELD.length()), value);
			}
		});
		RecordForm form = new RecordForm(visit, revision, action, Shown.lines(comment), fields);
		return change(id, form, () -> act(id, form), model, response, next);
	}

	@PostMapping("/cancel")
	String cancel(@PathVariable UUID id, Model model, HttpServletResponse response, RedirectAttributes next) {
		return change(id, null, () -> moves.cancel(caller.get(), id), model, response, next);
	}

	@PostMapping("/retry")
	String retry(@PathVariable UUID id, Model model, HttpServletResponse response, RedirectAttributes next) {
		return change(id, null, () -> deliveries.retry(caller.get(), id), model, response, next);
	}

	@PostMapping("/close")
	String close(@PathVariable UUID id, Model model, HttpServletResponse response, RedirectAttributes next) {
		return change(id, null, () -> deliveries.close(caller.get(), id), model, response, next);
	}

	private InstanceAnswer act(UUID id, RecordForm form) {
		InstanceForCaller found = queries.get(caller.get(), id);
		if (form.visit() == found.opened().current().visit() && !form.fits(found)) {
			// Someone else changed a field in this state. The old inputs would undo that.
			throw new RequestRefusedException(ErrorCode.STALE_VIEW, "The data changed since you opened this page");
		}
		Map<String, Object> changes = form.fits(found) ? form.changes(found) : Map.of();
		return moves.act(caller.get(), id, new ActionRequest(form.visit(), form.action(), form.comment(), changes));
	}

	private String change(UUID id, RecordForm form, Supplier<InstanceAnswer> change, Model model,
			HttpServletResponse response, RedirectAttributes next) {
		Refusal refusal;
		try {
			InstanceAnswer answer = change.get();
			next.addFlashAttribute("done", "Done. The record is now in " + answer.state() + ", status " + answer.status() + ".");
			next.addAttribute("id", id);
			return "redirect:/records/{id}";
		}
		catch (RequestRefusedException ex) {
			refusal = Refusal.of(ex);
		}
		catch (MoveRefusedException ex) {
			refusal = Refusal.of(ex);
		}
		response.setStatus(refusal.status().value());
		model.addAttribute("refusal", refusal);
		return show(id, form, model);
	}

	private String show(UUID id, RecordForm form, Model model) {
		InstanceForCaller found = queries.get(caller.get(), id);
		RecordForm typed = (form != null && form.fits(found)) ? form : null;
		model.addAttribute("record",
				RecordView.of(found, queries.history(caller.get(), id), caller.get().id(), typed));
		model.addAttribute("comment", (typed != null) ? typed.comment() : null);
		return "record";
	}

}
