package com.stagepost.server.page;

import java.util.List;

import com.stagepost.server.definition.DefinitionService;
import com.stagepost.server.instance.InstanceQueryService;
import com.stagepost.server.instance.ListedInstance;
import com.stagepost.server.security.Caller;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The pages with lists of records: my inbox, my records and the status page.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Controller
class ListController {

	private final InstanceQueryService queries;

	private final DefinitionService definitions;

	private final CurrentCaller caller;

	ListController(InstanceQueryService queries, DefinitionService definitions, CurrentCaller caller) {
		this.queries = queries;
		this.definitions = definitions;
		this.caller = caller;
	}

	@GetMapping("/")
	String home() {
		return "redirect:/inbox";
	}

	@GetMapping("/inbox")
	String inbox(Model model) {
		return list("inbox", queries.inbox(caller.get()), model);
	}

	@GetMapping("/records")
	String myRecords(Model model) {
		return list("my-records", queries.startedBy(caller.get()), model);
	}

	/** For admins and workflow owners. */
	@GetMapping("/status")
	String status(Model model) {
		definitions.requireManager(caller.get());
		return list("status", queries.overview(caller.get()), model);
	}

	private String list(String page, List<ListedInstance> found, Model model) {
		Caller person = caller.get();
		model.addAttribute("records", found.stream().map(listed -> ListedRecord.of(listed, person.id())).toList());
		model.addAttribute("limit", InstanceQueryService.LIMIT);
		return page;
	}

}
