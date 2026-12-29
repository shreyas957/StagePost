package com.stagepost.server.page;

import java.util.List;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.workflow.VersionStatus;
import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.server.definition.ClientRegistrationService;
import com.stagepost.server.definition.DefinitionService;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;
import com.stagepost.server.security.CurrentCaller;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The pages where owners upload workflow files and admins publish them and register applications.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Controller
@RequestMapping("/workflows")
class WorkflowPageController {

	private final DefinitionService definitions;

	private final ClientRegistrationService registration;

	private final AccessRules access;

	private final CurrentCaller caller;

	WorkflowPageController(DefinitionService definitions, ClientRegistrationService registration, AccessRules access,
			CurrentCaller caller) {
		this.definitions = definitions;
		this.registration = registration;
		this.access = access;
		this.caller = caller;
	}

	@GetMapping
	String list(Model model) {
		Caller person = caller.get();
		definitions.requireManager(person);
		List<ClientService> clients = definitions.clients(person);
		List<WorkflowVersion> versions = definitions.versions(clients);
		model.addAttribute("clients",
				clients.stream()
					.map(client -> new ClientWithVersions(client,
							versions.stream()
								.filter(version -> version.clientServiceId() == client.id())
								.map(version -> ShownVersion.of(version, person.id()))
								.toList(),
							access.isOwner(person, client)))
					.toList());
		model.addAttribute("admin", access.isAdmin(person));
		return "workflows";
	}

	@PostMapping("/clients")
	String register(@RequestParam String clientKey, @RequestParam String oauthClientId, @RequestParam String ownerRole,
			@RequestParam String pageUrlHost, Model model, HttpServletResponse response, RedirectAttributes next) {
		try {
			registration.register(caller.get(), clientKey.strip(), oauthClientId.strip(), ownerRole.strip(),
					StringUtils.hasText(pageUrlHost) ? pageUrlHost.strip() : null);
		}
		catch (RequestRefusedException ex) {
			refuse(ex, model, response);
			return list(model);
		}
		next.addFlashAttribute("done", "Registered " + clientKey.strip() + ".");
		return "redirect:/workflows";
	}

	/** An empty form, or one that starts from an existing version. */
	@GetMapping("/{clientKey}/new")
	String write(@PathVariable String clientKey, @RequestParam(required = false) String workflow,
			@RequestParam(required = false) Integer version, Model model) {
		ClientService client = client(clientKey);
		String yaml = (workflow != null && version != null) ? version(client, workflow, version).yaml() : null;
		return form(clientKey, workflow, yaml, model);
	}

	@PostMapping("/{clientKey}/new")
	String upload(@PathVariable String clientKey, @RequestParam String workflow, @RequestParam String yaml, Model model,
			HttpServletResponse response, RedirectAttributes next) {
		// Browsers send every line break as \r\n
		String file = yaml.replace("\r\n", "\n");
		WorkflowVersion saved;
		try {
			saved = definitions.upload(caller.get(), clientKey, workflow.strip(), file);
		}
		catch (RequestRefusedException ex) {
			client(clientKey);
			refuse(ex, model, response);
			return form(clientKey, workflow, file, model);
		}
		return toVersion(clientKey, saved, "Saved as a draft. Someone else has to publish it.", next);
	}

	@GetMapping("/{clientKey}/{workflow}/{version}")
	String show(@PathVariable String clientKey, @PathVariable String workflow, @PathVariable int version, Model model) {
		Caller person = caller.get();
		ClientService client = client(clientKey);
		WorkflowVersion found = version(client, workflow, version);
		boolean draft = found.status() == VersionStatus.DRAFT;
		boolean mine = person.id().equals(found.draftedBy());
		model.addAttribute("clientKey", clientKey);
		model.addAttribute("version", ShownVersion.of(found, person.id()));
		model.addAttribute("lines", found.yaml().lines().toList());
		model.addAttribute("canPublish", draft && !mine && access.isAdmin(person));
		model.addAttribute("waitsForSomeoneElse", draft && (mine || !access.isAdmin(person)));
		model.addAttribute("owner", access.isOwner(person, client));
		return "workflow-version";
	}

	@PostMapping("/{clientKey}/{workflow}/{version}/publish")
	String publish(@PathVariable String clientKey, @PathVariable String workflow, @PathVariable int version,
			@RequestParam(required = false) String warningsReason, Model model, HttpServletResponse response,
			RedirectAttributes next) {
		WorkflowVersion published;
		try {
			published = definitions.publish(caller.get(), clientKey, workflow, version, warningsReason);
		}
		catch (RequestRefusedException ex) {
			refuse(ex, model, response);
			model.addAttribute("reason", warningsReason);
			return show(clientKey, workflow, version, model);
		}
		return toVersion(clientKey, published, "Published. New records use this version.", next);
	}

	private static String toVersion(String clientKey, WorkflowVersion version, String done, RedirectAttributes next) {
		next.addFlashAttribute("done", done);
		next.addAttribute("client", clientKey);
		next.addAttribute("workflow", version.workflowKey());
		next.addAttribute("version", version.version());
		return "redirect:/workflows/{client}/{workflow}/{version}";
	}

	private static String form(String clientKey, String workflow, String yaml, Model model) {
		model.addAttribute("clientKey", clientKey);
		model.addAttribute("workflow", workflow);
		model.addAttribute("yaml", yaml);
		return "workflow-new";
	}

	private static void refuse(RequestRefusedException ex, Model model, HttpServletResponse response) {
		Refusal refusal = Refusal.of(ex);
		response.setStatus(refusal.status().value());
		model.addAttribute("refusal", refusal);
	}

	/** The same answer for an unknown client and one that belongs to others. */
	private ClientService client(String clientKey) {
		return definitions.clients(caller.get())
			.stream()
			.filter(client -> client.clientKey().equals(clientKey))
			.findFirst()
			.orElseThrow(RequestRefusedException::notFound);
	}

	private WorkflowVersion version(ClientService client, String workflow, int number) {
		return definitions.versions(List.of(client))
			.stream()
			.filter(version -> version.workflowKey().equals(workflow) && version.version() == number)
			.findFirst()
			.orElseThrow(RequestRefusedException::notFound);
	}

	record ClientWithVersions(ClientService client, List<ShownVersion> versions, boolean owner) {
	}

}
