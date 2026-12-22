package online.hegner.mwapigen.apigen.rest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import online.hegner.mwapigen.apigen.Config;
import org.apache.hc.core5.http.Method;
import online.hegner.mwapigen.apigen.Generator;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Builds the REST generation model from the discovery document and OpenAPI specs. */
@Slf4j
public class RestModelBuilder {

	private static final ObjectMapper JSON = JsonMapper.builder().build();
	private static final ObjectMapper YAML = YAMLMapper.builder().build();
	private static final List<String> METHOD_ORDER = List.of("get", "post", "put", "patch", "delete");

	private final Config cfg;
	private final Generator.JsonSource src;

	public RestModelBuilder(Config cfg, Generator.JsonSource src) {
		this.cfg = cfg;
		this.src = src;
	}

	public RestApiModel build() {
		var restCfg = cfg.rest();
		if(restCfg == null || !restCfg.enabled())
			return RestApiModel.empty();

		var groups = new HashSet<>(restCfg.groups());
		var merged = new LinkedHashMap<String, RestModule>();
		for(var wiki : cfg.wikis()) {
			var discoveryUrl = wiki.restDiscoveryURL();
			JsonNode discovery;
			try {
				discovery = parse(discoveryUrl, src.getJson(discoveryUrl));
			} catch(Exception e) {
				log.warn("Skipping REST discovery for site {} ({}): {}", wiki.name(), discoveryUrl, e.getMessage());
				continue;
			}
			var restRoot = discoveryRoot(discovery, discoveryUrl);
			var modulesNode = discovery.path("modules");
			if(!modulesNode.isObject()) {
				log.warn("REST discovery for site {} has no modules: {}", wiki.name(), discoveryUrl);
				continue;
			}

			var entries = new ArrayList<Map.Entry<String, JsonNode>>();
			for(var e : modulesNode.properties())
				entries.add(e);
			entries.sort(Map.Entry.comparingByKey());

			for(var entry : entries) {
				var moduleId = entry.getKey();
				var moduleNode = entry.getValue();
				if(!inGroups(moduleNode, groups))
					continue;
				var specUrl = text(moduleNode, "spec");
				if(specUrl == null || specUrl.isBlank()) {
					log.warn("Skipping REST module {} with no OpenAPI spec URL", moduleId);
					continue;
				}
				JsonNode spec;
				try {
					spec = parse(specUrl, src.getJson(specUrl));
				} catch(Exception e) {
					log.warn("Skipping unreadable REST spec {}: {}", specUrl, e.getMessage());
					continue;
				}
				if(!spec.path("paths").isObject()) {
					log.warn("Skipping non-OpenAPI REST spec {}", specUrl);
					continue;
				}
				var base = moduleBase(restRoot, text(moduleNode, "base"), spec);
				var suffix = RestNaming.packageSuffix(moduleId);
				var built = new ModuleBuilder(moduleId, suffix, base, spec,
					List.of(wiki.name())).build();
				mergeModule(merged, built);
			}
		}
		var modules = new ArrayList<>(merged.values());
		modules.sort(Comparator.comparing(RestModule::getModuleId));
		return new RestApiModel(mergeDuplicateModels(modules));
	}

	private static void mergeModule(Map<String, RestModule> merged, RestModule incoming) {
		var existing = merged.get(incoming.getModuleId());
		if(existing == null) {
			merged.put(incoming.getModuleId(), incoming);
			return;
		}
		var ops = new LinkedHashMap<String, RestOperation>();
		for(var op : existing.getOperations())
			ops.put(op.getOperationId(), op);
		for(var op : incoming.getOperations()) {
			var current = ops.get(op.getOperationId());
			if(current == null)
				ops.put(op.getOperationId(), op);
			else
				ops.put(op.getOperationId(), mergeOperation(current, op));
		}
		var models = new LinkedHashMap<String, RestModelClass>();
		for(var m : existing.getModels())
			models.put(m.getName(), m);
		for(var m : incoming.getModels()) {
			var current = models.get(m.getName());
			if(current == null)
				models.put(m.getName(), m);
			else
				models.put(m.getName(), mergeModel(current, m));
		}
		var opsList = new ArrayList<>(ops.values());
		opsList.sort(Comparator.comparing(RestOperation::getClassName));
		var modelsList = new ArrayList<>(models.values());
		modelsList.sort(Comparator.comparing(RestModelClass::getName));
		var base = existing.getBase().isBlank() ? incoming.getBase() : existing.getBase();
		merged.put(incoming.getModuleId(), new RestModule(incoming.getModuleId(),
			incoming.getPackageSuffix(), base, List.copyOf(opsList), List.copyOf(modelsList)));
	}

	private static RestOperation mergeOperation(RestOperation a, RestOperation b) {
		var sites = new LinkedHashSet<String>(a.getSupportedSites());
		sites.addAll(b.getSupportedSites());
		return new RestOperation(a.getOperationId(), a.getPackageSuffix(), a.getClassName(),
			a.getMethod(), a.getBase(), a.getPath(), a.getSummary(), a.getDescription(),
			a.getPathParams(), a.getQueryParams(), a.getHeaderParams(), a.getBody(),
			a.getResponse(), List.copyOf(sites));
	}

	private static RestModelClass mergeModel(RestModelClass a, RestModelClass b) {
		var fields = new LinkedHashMap<String, RestField>();
		for(var f : a.getFields())
			fields.put(f.getRawName(), f);
		for(var f : b.getFields())
			fields.putIfAbsent(f.getRawName(), f);
		var list = new ArrayList<>(fields.values());
		list.sort(Comparator.comparing(RestField::getRawName));
		return new RestModelClass(a.getName(), a.getPackageSuffix(), a.getDescription(), List.copyOf(list));
	}

	private record ModelEntry(RestModule module, RestModelClass model) {}

	private record DuplicateGroup(String signature, List<ModelEntry> entries) {}

	private record MergedGroup(List<ModelEntry> entries, String name, RestModelClass canonical) {}

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
	private static final Pattern CLASS_TOKEN = Pattern.compile("[A-Z]?[a-z]+|[A-Z]+|[0-9]+");
	private static final Set<String> HTTP_METHOD_TOKENS = Set.of(
		"Get", "Post", "Put", "Patch", "Delete", "Head", "Options");

	/**
	 * Merges structurally identical models across modules into shared classes
	 * in {@code rest.models.common}, and rewrites all model/operation type
	 * references accordingly. Nested response classes like the per-operation
	 * {@code ...ResponseLicense} copies collapse into one {@code License}.
	 */
	private List<RestModule> mergeDuplicateModels(List<RestModule> modules) {
		var entries = new ArrayList<ModelEntry>();
		var localByModule = new IdentityHashMap<RestModule, Map<String, RestModelClass>>();
		for(var module : modules) {
			var local = new HashMap<String, RestModelClass>();
			for(var model : module.getModels()) {
				local.put(model.getName(), model);
				entries.add(new ModelEntry(module, model));
			}
			localByModule.put(module, local);
		}
		if(entries.isEmpty())
			return withModelImports(modules);

		var memo = new IdentityHashMap<RestModelClass, String>();
		var grouped = new LinkedHashMap<String, List<ModelEntry>>();
		for(var entry : entries) {
			var sig = modelSignature(entry.model(), entry.module(), localByModule,
				memo, java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
			grouped.computeIfAbsent(sig, k -> new ArrayList<>()).add(entry);
		}

		var reservedNames = new HashSet<String>();
		for(var group : grouped.values())
			if(group.size() == 1)
				reservedNames.add(group.getFirst().model().getName());

		var duplicateGroups = new ArrayList<DuplicateGroup>();
		for(var groupedEntry : grouped.entrySet()) {
			var group = groupedEntry.getValue();
			if(group.size() < 2)
				continue;
			group.sort(Comparator.comparing((ModelEntry e) -> e.module().getModuleId())
				.thenComparing(e -> e.model().getName()));
			duplicateGroups.add(new DuplicateGroup(groupedEntry.getKey(), List.copyOf(group)));
		}
		if(duplicateGroups.isEmpty())
			return withModelImports(modules);

		var names = assignDuplicateNames(duplicateGroups, reservedNames);
		var mergedByModel = new IdentityHashMap<RestModelClass, MergedGroup>();
		var groups = new ArrayList<MergedGroup>();
		for(var duplicateGroup : duplicateGroups) {
			var group = duplicateGroup.entries();
			var name = names.get(duplicateGroup.signature());
			var rep = group.getFirst();
			var canonical = new RestModelClass(name, "common", rep.model().getDescription(),
				rep.model().getFields(), List.of());
			var merged = new MergedGroup(group, name, canonical);
			groups.add(merged);
			for(var entry : group)
				mergedByModel.put(entry.model(), merged);
		}

		var renamesByModule = new IdentityHashMap<RestModule, Map<String, String>>();
		for(var module : modules) {
			var renames = new HashMap<String, String>();
			for(var model : module.getModels()) {
				var merged = mergedByModel.get(model);
				if(merged != null)
					renames.put(model.getName(), merged.name());
			}
			renamesByModule.put(module, renames);
		}

		// Rewrite fields of the merged common models using their representative
		// module's name mapping, then rebuild every module's models/operations.
		var finalCanonical = new IdentityHashMap<MergedGroup, RestModelClass>();
		for(var group : groups) {
			var rep = group.entries().getFirst();
			var renames = renamesByModule.get(rep.module());
			var fields = new ArrayList<RestField>();
			for(var field : rep.model().getFields())
				fields.add(rewriteField(field, renames));
			fields.sort(Comparator.comparing(RestField::getRawName));
			var rewritten = new RestModelClass(group.name(), "common", rep.model().getDescription(),
				List.copyOf(fields), List.of());
			finalCanonical.put(group, rewritten);
		}

		var rebuilt = new ArrayList<RestModule>();
		for(var module : modules) {
			var renames = renamesByModule.get(module);
			var models = new ArrayList<RestModelClass>();
			var seenModels = new HashSet<String>();
			for(var model : module.getModels()) {
				var merged = mergedByModel.get(model);
				var rewritten = merged != null
					? finalCanonical.get(merged)
					: rewriteModel(model, renames);
				var key = rewritten.getPackageSuffix()+"\0"+rewritten.getName();
				if(seenModels.add(key))
					models.add(rewritten);
			}
			models.sort(Comparator.comparing(RestModelClass::getName));
			var operations = new ArrayList<RestOperation>();
			for(var op : module.getOperations())
				operations.add(rewriteOperation(op, renames));
			rebuilt.add(new RestModule(module.getModuleId(), module.getPackageSuffix(), module.getBase(),
				List.copyOf(operations), List.copyOf(models)));
		}

		// Compute model imports and operation imports from the final package layout.
		var packagesByName = new HashMap<String, Set<String>>();
		var uniqueModels = new LinkedHashMap<String, RestModelClass>();
		for(var module : rebuilt) {
			for(var model : module.getModels()) {
				var key = model.getPackageSuffix()+"\0"+model.getName();
				uniqueModels.putIfAbsent(key, model);
				packagesByName.computeIfAbsent(model.getName(), k -> new TreeSet<>())
					.add(model.getPackageSuffix());
			}
		}
		var finalModels = new HashMap<String, RestModelClass>();
		for(var e : uniqueModels.entrySet()) {
			var model = e.getValue();
			var imports = new TreeSet<String>();
			for(var field : model.getFields())
				collectImports(field.getJavaType(), model.getPackageSuffix(), packagesByName, imports);
			finalModels.put(e.getKey(), new RestModelClass(model.getName(), model.getPackageSuffix(),
				model.getDescription(), model.getFields(), List.copyOf(imports)));
		}

		var result = new ArrayList<RestModule>();
		for(var module : rebuilt) {
			var models = new ArrayList<RestModelClass>();
			for(var model : module.getModels())
				models.add(finalModels.get(model.getPackageSuffix()+"\0"+model.getName()));
			var operations = new ArrayList<RestOperation>();
			for(var op : module.getOperations()) {
				var imports = new TreeSet<String>();
				collectOperationImports(op, packagesByName, imports);
				operations.add(new RestOperation(op.getOperationId(), op.getPackageSuffix(),
					op.getClassName(), op.getMethod(), op.getBase(), op.getPath(), op.getSummary(),
					op.getDescription(), op.getPathParams(), op.getQueryParams(), op.getHeaderParams(),
					op.getBody(), op.getResponse(), op.getSupportedSites(), List.copyOf(imports)));
			}
			result.add(new RestModule(module.getModuleId(), module.getPackageSuffix(), module.getBase(),
				List.copyOf(operations), List.copyOf(models)));
		}
		return result;
	}

	private static List<RestModule> withModelImports(List<RestModule> modules) {
		var packagesByName = new HashMap<String, Set<String>>();
		for(var module : modules) {
			for(var model : module.getModels())
				packagesByName.computeIfAbsent(model.getName(), k -> new TreeSet<>())
					.add(model.getPackageSuffix());
		}
		var result = new ArrayList<RestModule>();
		for(var module : modules) {
			var operations = new ArrayList<RestOperation>();
			for(var op : module.getOperations()) {
				var imports = new TreeSet<String>();
				collectOperationImports(op, packagesByName, imports);
				operations.add(new RestOperation(op.getOperationId(), op.getPackageSuffix(),
					op.getClassName(), op.getMethod(), op.getBase(), op.getPath(), op.getSummary(),
					op.getDescription(), op.getPathParams(), op.getQueryParams(), op.getHeaderParams(),
					op.getBody(), op.getResponse(), op.getSupportedSites(), List.copyOf(imports)));
			}
			result.add(new RestModule(module.getModuleId(), module.getPackageSuffix(), module.getBase(),
				List.copyOf(operations), module.getModels()));
		}
		return result;
	}

	private String modelSignature(RestModelClass model, RestModule module,
			Map<RestModule, Map<String, RestModelClass>> localByModule,
			Map<RestModelClass, String> memo, Set<RestModelClass> stack) {
		var cached = memo.get(model);
		if(cached != null)
			return cached;
		if(!stack.add(model))
			return "<cycle>";
		var local = localByModule.get(module);
		var fields = new ArrayList<>(model.getFields());
		fields.sort(Comparator.comparing(RestField::getRawName));
		var sb = new StringBuilder("model{");
		for(var field : fields) {
			sb.append(field.getRawName()).append('\0')
				.append(field.getJavaName()).append('\0')
				.append(typeSignature(field.getJavaType(), module, localByModule, local, memo, stack))
				.append('\n');
		}
		sb.append('}');
		stack.remove(model);
		var sig = sb.toString();
		memo.put(model, sig);
		return sig;
	}

	private String typeSignature(String type, RestModule module,
			Map<RestModule, Map<String, RestModelClass>> localByModule,
			Map<String, RestModelClass> local, Map<RestModelClass, String> memo,
			Set<RestModelClass> stack) {
		if(type == null)
			return "";
		var matcher = IDENTIFIER.matcher(type);
		var sb = new StringBuilder();
		while(matcher.find()) {
			var token = matcher.group();
			var target = local.get(token);
			var replacement = target == null
				? token
				: "<"+modelSignature(target, module, localByModule, memo, stack)+">";
			matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(sb);
		return sb.toString();
	}

	private Map<String, String> assignDuplicateNames(List<DuplicateGroup> groups, Set<String> reservedNames) {
		var used = new HashSet<String>(reservedNames);
		var assigned = new HashMap<String, String>();
		var ordered = new ArrayList<>(groups);
		ordered.sort(Comparator.comparing(DuplicateGroup::signature));

		var baseCounts = new HashMap<String, Integer>();
		var bases = new HashMap<String, String>();
		for(var group : ordered) {
			var base = canonicalBaseName(group.entries());
			bases.put(group.signature(), base);
			baseCounts.merge(base, 1, Integer::sum);
		}
		var unresolved = new ArrayList<DuplicateGroup>();
		for(var group : ordered) {
			var base = bases.get(group.signature());
			if(baseCounts.get(base) == 1 && used.add(base))
				assigned.put(group.signature(), base);
			else
				unresolved.add(group);
		}

		var descriptiveCounts = new HashMap<String, Integer>();
		var descriptive = new HashMap<String, String>();
		for(var group : unresolved) {
			var candidate = descriptiveGroupName(group.entries(), bases.get(group.signature()));
			if(candidate == null)
				continue;
			descriptive.put(group.signature(), candidate);
			if(!used.contains(candidate))
				descriptiveCounts.merge(candidate, 1, Integer::sum);
		}
		var remaining = new ArrayList<DuplicateGroup>();
		for(var group : unresolved) {
			var candidate = descriptive.get(group.signature());
			if(candidate != null && descriptiveCounts.getOrDefault(candidate, 0) == 1 && used.add(candidate))
				assigned.put(group.signature(), candidate);
			else
				remaining.add(group);
		}

		var representativeCounts = new HashMap<String, Integer>();
		var representatives = new HashMap<String, String>();
		for(var group : remaining) {
			var candidate = representativeGroupName(group.entries(), bases.get(group.signature()));
			representatives.put(group.signature(), candidate);
			if(!used.contains(candidate))
				representativeCounts.merge(candidate, 1, Integer::sum);
		}
		for(var group : remaining) {
			var candidate = representatives.get(group.signature());
			if(used.contains(candidate) || representativeCounts.getOrDefault(candidate, 0) > 1)
				candidate = withReproducibleSuffix(candidate, group.signature(), used);
			while(!used.add(candidate))
				candidate = withReproducibleSuffix(candidate, group.signature(), used);
			assigned.put(group.signature(), candidate);
		}
		return assigned;
	}

	/** Descriptive name built from the tokens shared by every member of a duplicate group. */
	private String descriptiveGroupName(List<ModelEntry> group, String base) {
		var tokenLists = new ArrayList<List<String>>();
		for(var entry : group)
			tokenLists.add(contextTokens(entry.model().getName()));
		var prefix = longestCommonPrefix(tokenLists);
		var suffix = longestCommonSuffix(tokenLists);
		var minLength = tokenLists.stream().mapToInt(List::size).min().orElse(0);
		var combined = new ArrayList<String>();
		if(prefix.size() == minLength) {
			combined.addAll(prefix);
		}
		else if(prefix.size() + suffix.size() <= minLength) {
			combined.addAll(prefix);
			combined.addAll(suffix);
		}
		var candidate = joinNameTokens(combined);
		if(candidate == null || candidate.equals(base))
			return null;
		return candidate;
	}

	/** Fallback naming from the shortest/closest member, used when shared tokens are too generic. */
	private String representativeGroupName(List<ModelEntry> group, String base) {
		var representative = group.stream()
			.min(Comparator.comparingInt((ModelEntry e) -> strippedName(e.model().getName()).length())
				.thenComparing(e -> e.model().getName()))
			.orElseThrow();
		var tokens = contextTokens(representative.model().getName());
		var meaningful = new ArrayList<String>();
		for(int i = 0; i < tokens.size(); i++) {
			var token = tokens.get(i);
			var marker = "Response".equals(token) || "Request".equals(token);
			if(marker && i < tokens.size() - 1)
				continue;
			meaningful.add(token);
		}
		var candidate = joinNameTokens(meaningful);
		return candidate == null ? base : candidate;
	}

	private List<String> contextTokens(String className) {
		var tokens = new ArrayList<>(nameTokens(className));
		if(!tokens.isEmpty() && HTTP_METHOD_TOKENS.contains(tokens.getFirst()))
			tokens.removeFirst();
		return tokens;
	}

	private List<String> nameTokens(String className) {
		var matcher = CLASS_TOKEN.matcher(strippedName(className));
		var tokens = new ArrayList<String>();
		while(matcher.find())
			tokens.add(matcher.group());
		return tokens;
	}

	private String joinNameTokens(List<String> tokens) {
		if(tokens.isEmpty())
			return null;
		var sb = new StringBuilder();
		for(var token : tokens)
			sb.append(token);
		var joined = sb.toString();
		if(joined.isEmpty())
			return null;
		if(!Character.isJavaIdentifierStart(joined.charAt(0)))
			joined = "X"+joined;
		return joined;
	}

	private static List<String> longestCommonPrefix(List<List<String>> lists) {
		if(lists.isEmpty())
			return List.of();
		var first = lists.getFirst();
		int max = first.size();
		for(var list : lists)
			max = Math.min(max, list.size());
		int len = 0;
		while(len < max) {
			var token = first.get(len);
			boolean all = true;
			for(var list : lists) {
				if(!token.equals(list.get(len))) {
					all = false;
					break;
				}
			}
			if(!all)
				break;
			len++;
		}
		return List.copyOf(first.subList(0, len));
	}

	private static String withReproducibleSuffix(String base, String signature, Set<String> used) {
		for(int length = 6; length <= 32; length += 2) {
			var candidate = base + hashLetters(signature, length);
			if(!used.contains(candidate))
				return candidate;
		}
		throw new IllegalStateException("Cannot assign unique model name for " + base);
	}

	private static String hashLetters(String value, int length) {
		try {
			var digest = java.security.MessageDigest.getInstance("SHA-256")
				.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			var sb = new StringBuilder(length);
			for(int i = 0; i < length; i++)
				sb.append((char)('A' + ((digest[i % digest.length] & 0xff) % 26)));
			return sb.toString();
		} catch(java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private String canonicalBaseName(List<ModelEntry> group) {
		var tokenLists = new ArrayList<List<String>>();
		for(var entry : group)
			tokenLists.add(relativeModelTokens(entry.model().getName()));
		var common = longestCommonSuffix(tokenLists);
		if(common.isEmpty()) {
			var shortest = group.stream()
				.min(Comparator.comparingInt((ModelEntry e) -> strippedName(e.model().getName()).length())
					.thenComparing(e -> e.model().getName()))
				.orElseThrow();
			common = relativeModelTokens(shortest.model().getName());
		}
		var candidate = joinNameTokens(common);
		return candidate == null ? "Model" : candidate;
	}

	private String strippedName(String className) {
		return className;
	}

	private List<String> relativeModelTokens(String className) {
		var matcher = CLASS_TOKEN.matcher(strippedName(className));
		var tokens = new ArrayList<String>();
		while(matcher.find())
			tokens.add(matcher.group());
		if(tokens.isEmpty())
			return List.of("Model");
		int marker = -1;
		for(int i = 0; i < tokens.size(); i++)
			if("Response".equals(tokens.get(i)) || "Request".equals(tokens.get(i)))
				marker = i;
		if(marker >= 0 && marker + 1 < tokens.size())
			return List.copyOf(tokens.subList(marker + 1, tokens.size()));
		return List.copyOf(tokens);
	}

	private static List<String> longestCommonSuffix(List<List<String>> lists) {
		if(lists.isEmpty())
			return List.of();
		var first = lists.getFirst();
		int max = first.size();
		for(var list : lists)
			max = Math.min(max, list.size());
		int len = 0;
		while(len < max) {
			var token = first.get(first.size() - 1 - len);
			boolean all = true;
			for(var list : lists) {
				if(!token.equals(list.get(list.size() - 1 - len))) {
					all = false;
					break;
				}
			}
			if(!all)
				break;
			len++;
		}
		return List.copyOf(first.subList(first.size() - len, first.size()));
	}

	private static RestModelClass rewriteModel(RestModelClass model, Map<String, String> renames) {
		var fields = new ArrayList<RestField>();
		for(var field : model.getFields())
			fields.add(rewriteField(field, renames));
		return new RestModelClass(model.getName(), model.getPackageSuffix(), model.getDescription(),
			List.copyOf(fields), model.getImports());
	}

	private static RestField rewriteField(RestField field, Map<String, String> renames) {
		return new RestField(field.getRawName(), field.getJavaName(),
			rewriteType(field.getJavaType(), renames), field.isRequired(), field.getDescription());
	}

	private static RestParameter rewriteParameter(RestParameter p, Map<String, String> renames) {
		return new RestParameter(p.getRawName(), p.getJavaName(),
			rewriteType(p.getJavaType(), renames), p.isRequired(), p.isBinary(), p.isTitle(),
			p.getDescription());
	}

	private static RestBody rewriteBody(RestBody body, Map<String, String> renames) {
		if(body == null)
			return null;
		var fields = new ArrayList<RestParameter>();
		for(var f : body.getFields())
			fields.add(rewriteParameter(f, renames));
		return new RestBody(body.getKind(), body.isRequired(),
			rewriteType(body.getJavaType(), renames), List.copyOf(fields));
	}

	private static RestResponse rewriteResponse(RestResponse response, Map<String, String> renames) {
		if(response == null)
			return null;
		return new RestResponse(response.getKind(),
			rewriteType(response.getJavaType(), renames), response.getContentType());
	}

	private static RestOperation rewriteOperation(RestOperation op, Map<String, String> renames) {
		return new RestOperation(op.getOperationId(), op.getPackageSuffix(), op.getClassName(),
			op.getMethod(), op.getBase(), op.getPath(), op.getSummary(), op.getDescription(),
			rewriteParameters(op.getPathParams(), renames),
			rewriteParameters(op.getQueryParams(), renames),
			rewriteParameters(op.getHeaderParams(), renames),
			rewriteBody(op.getBody(), renames),
			rewriteResponse(op.getResponse(), renames),
			op.getSupportedSites());
	}

	private static List<RestParameter> rewriteParameters(List<RestParameter> params,
			Map<String, String> renames) {
		var result = new ArrayList<RestParameter>();
		for(var p : params)
			result.add(rewriteParameter(p, renames));
		return List.copyOf(result);
	}

	private static String rewriteType(String type, Map<String, String> renames) {
		if(type == null || renames.isEmpty())
			return type;
		var matcher = IDENTIFIER.matcher(type);
		var sb = new StringBuilder();
		while(matcher.find()) {
			var replacement = renames.get(matcher.group());
			matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
				replacement != null ? replacement : matcher.group()));
		}
		matcher.appendTail(sb);
		return sb.toString();
	}

	private static void collectImports(String type, String ownPackage,
			Map<String, Set<String>> packagesByName, Set<String> imports) {
		if(type == null)
			return;
		var matcher = IDENTIFIER.matcher(type);
		while(matcher.find()) {
			var packages = packagesByName.get(matcher.group());
			if(packages != null && !packages.contains(ownPackage))
				imports.addAll(packages);
		}
	}

	private static void collectOperationImports(RestOperation op,
			Map<String, Set<String>> packagesByName, Set<String> imports) {
		// Operation classes live in endpoints.<module>, separate from every
		// models package, so their model imports must include their own module
		// package as well as rest.models.common.
		collectImports(op.getResponse().getJavaType(), "", packagesByName, imports);
		if(op.getBody() != null) {
			collectImports(op.getBody().getJavaType(), "", packagesByName, imports);
			for(var f : op.getBody().getFields())
				collectImports(f.getJavaType(), "", packagesByName, imports);
		}
		for(var p : op.getPathParams())
			collectImports(p.getJavaType(), "", packagesByName, imports);
		for(var p : op.getQueryParams())
			collectImports(p.getJavaType(), "", packagesByName, imports);
		for(var p : op.getHeaderParams())
			collectImports(p.getJavaType(), "", packagesByName, imports);
	}

	private static boolean inGroups(JsonNode moduleNode, Set<String> groups) {
		var moduleGroups = moduleNode.path("info").path("groups");
		// Discovery 1.0 does not classify modules into groups. Such modules
		// are available in every group filter rather than silently dropped.
		if(!moduleGroups.isArray() || moduleGroups.isEmpty())
			return true;
		for(var g : moduleGroups)
			if(groups.contains(g.stringValue()))
				return true;
		return false;
	}

	private static JsonNode parse(String url, String body) {
		var trimmed = body == null ? "" : body.stripLeading();
		if(trimmed.startsWith("{"))
			return JSON.readTree(trimmed);
		return YAML.readTree(trimmed);
	}

	private static String discoveryRoot(JsonNode discovery, String discoveryUrl) {
		var servers = discovery.path("servers");
		if(servers.isArray() && !servers.isEmpty()) {
			var url = text(servers.get(0), "url");
			if(url != null && !url.isBlank())
				return stripTrailingSlash(url);
		}
		var marker = "/specs/v0/discovery";
		if(discoveryUrl.endsWith(marker))
			return discoveryUrl.substring(0, discoveryUrl.length() - marker.length());
		throw new IllegalStateException("Cannot determine REST root from discovery "+discoveryUrl);
	}

	private static String moduleBase(String restRoot, String discoveryBase, JsonNode spec) {
		var base = discoveryBase;
		if(base == null || base.isBlank()) {
			var servers = spec.path("servers");
			if(servers.isArray() && !servers.isEmpty())
				base = text(servers.get(0), "url");
		}
		if(base == null || base.isBlank())
			return "";
		base = stripTrailingSlash(base);
		if(base.startsWith(restRoot))
			return base.substring(restRoot.length());
		if(base.startsWith("http://") || base.startsWith("https://"))
			return base;
		return base.startsWith("/") ? base : "/"+base;
	}

	private static String stripTrailingSlash(String value) {
		while(value.endsWith("/") && value.length() > 1)
			value = value.substring(0, value.length() - 1);
		return value;
	}

	private static String text(JsonNode node, String field) {
		var value = node.get(field);
		return value == null || value.isNull() ? null : value.stringValue();
	}

	private static boolean bool(JsonNode node, String field) {
		var value = node.get(field);
		return value != null && !value.isNull() && value.booleanValue();
	}

	private final class ModuleBuilder {
		private final String moduleId;
		private final String packageSuffix;
		private final String base;
		private final JsonNode spec;
		private final List<String> sites;
		private final List<RestOperation> operations = new ArrayList<>();
		private final List<RestModelClass> models = new ArrayList<>();
		private final Map<String, String> refToType = new HashMap<>();
		private final Set<String> usedModelNames = new HashSet<>();
		private final Set<String> usedOperationNames = new HashSet<>();
		private boolean requestModel;

		ModuleBuilder(String moduleId, String packageSuffix, String base, JsonNode spec, List<String> sites) {
			this.moduleId = moduleId;
			this.packageSuffix = packageSuffix;
			this.base = base;
			this.spec = spec;
			this.sites = sites;
		}

		RestModule build() {
			var paths = spec.path("paths");
			var pathNames = new ArrayList<String>();
			for(var e : paths.properties())
				pathNames.add(e.getKey());
			pathNames.sort(Comparator.naturalOrder());
			for(var path : pathNames) {
				var pathItem = paths.get(path);
				if(pathItem == null || !pathItem.isObject())
					continue;
				for(var method : METHOD_ORDER) {
					var op = pathItem.get(method);
					if(op == null || !op.isObject())
						continue;
					operations.add(buildOperation(path, method, op, pathItem));
				}
			}
			models.sort(Comparator.comparing(RestModelClass::getName));
			return new RestModule(moduleId, packageSuffix, base, List.copyOf(operations), List.copyOf(models));
		}

		private RestOperation buildOperation(String path, String method, JsonNode opNode, JsonNode pathItem) {
			var rawOpId = text(opNode, "operationId");
			var operationId = RestNaming.operationId(rawOpId, method, path);
			var className = uniqueOperationName(RestNaming.operationClassName(operationId));
			var opContext = RestNaming.operationClassName(operationId);
			var usedParamNames = new LinkedHashSet<String>();
			var paramNodes = new LinkedHashMap<String, JsonNode>();
			addParameters(paramNodes, pathItem.path("parameters"));
			addParameters(paramNodes, opNode.path("parameters"));
			var pathParams = new ArrayList<RestParameter>();
			var queryParams = new ArrayList<RestParameter>();
			var headerParams = new ArrayList<RestParameter>();
			for(var entry : paramNodes.values()) {
				var p = entry;
				var location = p.path("in").stringValue();
				var rawName = p.path("name").stringValue();
				if("header".equals(location) && "content-type".equalsIgnoreCase(rawName))
					continue;
				var schema = resolveSchema(p.path("schema"));
				var required = "path".equals(location) || bool(p, "required");
				var javaName = uniqueName(RestNaming.javaName(rawName), usedParamNames);
				var context = opContext + RestNaming.pascal(javaName);
				var javaType = mapSchema(schema, context);
				var description = RestNaming.safeJavadoc(text(p, "description") != null
					? text(p, "description") : text(schema, "description"));
				var isTitle = "path".equals(location) && "title".equals(rawName);
				var binary = isBinary(schema);
				var param = new RestParameter(rawName, javaName, javaType, required, binary, isTitle, description);
				switch(location) {
					case "path" -> pathParams.add(param);
					case "query" -> queryParams.add(param);
					case "header" -> headerParams.add(param);
					default -> { }
				}
			}
			pathParams.sort(Comparator.comparingInt(p -> {
				int i = path.indexOf("{"+p.getRawName()+"}");
				return i < 0 ? Integer.MAX_VALUE : i;
			}));
			queryParams.sort(Comparator.comparing(RestParameter::getRawName));
			headerParams.sort(Comparator.comparing(RestParameter::getRawName));

			var body = buildBody(opNode.path("requestBody"), opContext);
			var response = buildResponse(opNode.path("responses"), opContext);
			return new RestOperation(operationId, packageSuffix, className, Method.valueOf(method.toUpperCase(Locale.ROOT)),
				base, path, RestNaming.safeJavadoc(text(opNode, "summary")),
				RestNaming.safeJavadoc(text(opNode, "description")),
				List.copyOf(pathParams), List.copyOf(queryParams), List.copyOf(headerParams),
				body, response, List.copyOf(sites));
		}

		private void addParameters(Map<String, JsonNode> target, JsonNode params) {
			if(params == null || !params.isArray())
				return;
			for(var param : params) {
				var resolved = resolve(param);
				var key = resolved.path("in").stringValue()+":"+resolved.path("name").stringValue();
				target.put(key, resolved);
			}
		}

		private RestBody buildBody(JsonNode requestBody, String opContext) {
			if(requestBody == null || requestBody.isMissingNode() || requestBody.isNull())
				return null;
			var rb = resolve(requestBody);
			if(rb == null || rb.isMissingNode())
				return null;
			var required = bool(rb, "required");
			var content = rb.path("content");
			if(!content.isObject() || content.isEmpty())
				return null;
			String contentType;
			if(content.has("application/json"))
				contentType = "application/json";
			else if(content.has("application/x-www-form-urlencoded"))
				contentType = "application/x-www-form-urlencoded";
			else if(content.has("multipart/form-data"))
				contentType = "multipart/form-data";
			else
				contentType = content.properties().iterator().next().getKey();
			var media = content.get(contentType);
			var schema = media.path("schema");
			if("application/json".equals(contentType)) {
				requestModel = true;
				String type;
				try {
					type = mapSchema(schema, opContext + "Request");
				} finally {
					requestModel = false;
				}
				return new RestBody(RestBody.Kind.JSON, required, type, List.of());
			}
			var fields = new ArrayList<RestParameter>();
			var usedNames = new LinkedHashSet<String>();
			var collected = collectObject(schema);
			for(var entry : collected.properties().entrySet()) {
				var rawName = entry.getKey();
				var propSchema = resolveSchema(entry.getValue());
				var javaName = uniqueName(RestNaming.javaName(rawName), usedNames);
				var type = mapSchema(propSchema, opContext + RestNaming.pascal(javaName));
				var description = RestNaming.safeJavadoc(text(propSchema, "description"));
				fields.add(new RestParameter(rawName, javaName, type,
					collected.required().contains(rawName), isBinary(propSchema), false, description));
			}
			fields.sort(Comparator.comparing(RestParameter::getRawName));
			return new RestBody("multipart/form-data".equals(contentType)
				? RestBody.Kind.MULTIPART : RestBody.Kind.FORM, required, null, List.copyOf(fields));
		}

		private RestResponse buildResponse(JsonNode responses, String opContext) {
			if(responses == null || !responses.isObject() || responses.isEmpty())
				return new RestResponse(RestResponse.Kind.VOID, "Void", null);
			String status = null;
			if(responses.has("200"))
				status = "200";
			else {
				var codes = new ArrayList<String>();
				for(var e : responses.properties())
					if(e.getKey().matches("2\\d\\d"))
						codes.add(e.getKey());
				codes.sort(Comparator.naturalOrder());
				if(!codes.isEmpty())
					status = codes.get(0);
			}
			if(status == null)
				return new RestResponse(RestResponse.Kind.VOID, "Void", null);
			var resp = resolve(responses.get(status));
			var content = resp.path("content");
			if(!content.isObject() || content.isEmpty())
				return new RestResponse(RestResponse.Kind.VOID, "Void", null);
			String contentType;
			if(content.has("application/json"))
				contentType = "application/json";
			else
				contentType = content.properties().iterator().next().getKey();
			var media = content.get(contentType);
			var schema = media.path("schema");
			if(contentType.contains("json")) {
				var resolvedSchema = resolveSchema(schema);
				var kind = schemaKind(resolvedSchema);
				if(kind == SchemaKind.OBJECT) {
					var type = mapSchema(schema, opContext + "Response");
					return new RestResponse(RestResponse.Kind.JSON_OBJECT, type, contentType);
				}
				if(kind == SchemaKind.ARRAY) {
					var type = mapSchema(schema, opContext + "Response");
					return new RestResponse(RestResponse.Kind.JSON_ARRAY, type, contentType);
				}
				if(kind == SchemaKind.PRIMITIVE) {
					var type = mapSchema(schema, opContext + "Response");
					return new RestResponse(RestResponse.Kind.JSON_PRIMITIVE, type, contentType);
				}
				return new RestResponse(RestResponse.Kind.JSON_NODE, "JsonNode", contentType);
			}
			if(contentType.startsWith("text/") || contentType.contains("html") || contentType.contains("xml"))
				return new RestResponse(RestResponse.Kind.TEXT, "String", contentType);
			return new RestResponse(RestResponse.Kind.BINARY, "byte[]", contentType);
		}

		private SchemaKind schemaKind(JsonNode schema) {
			if(schema == null || schema.isMissingNode() || schema.isNull())
				return SchemaKind.NODE;
			if(schema.has("oneOf") || schema.has("anyOf"))
				return SchemaKind.NODE;
			var type = text(schema, "type");
			if(type == null) {
				if(schema.has("properties") || schema.has("allOf"))
					return SchemaKind.OBJECT;
				if(schema.has("items"))
					return SchemaKind.ARRAY;
				return SchemaKind.NODE;
			}
			return switch(type) {
				case "object" -> SchemaKind.OBJECT;
				case "array" -> SchemaKind.ARRAY;
				default -> SchemaKind.PRIMITIVE;
			};
		}

		private enum SchemaKind { OBJECT, ARRAY, PRIMITIVE, NODE }

		private record CollectedObject(Map<String, JsonNode> properties, Set<String> required) {}

		private CollectedObject collectObject(JsonNode schema) {
			var props = new TreeMap<String, JsonNode>();
			var required = new HashSet<String>();
			collectObjectInto(schema, props, required);
			return new CollectedObject(props, required);
		}

		private void collectObjectInto(JsonNode schema, Map<String, JsonNode> props, Set<String> required) {
			var resolved = resolveSchema(schema);
			if(resolved == null || resolved.isMissingNode())
				return;
			if(resolved.has("allOf")) {
				for(var part : resolved.get("allOf"))
					collectObjectInto(part, props, required);
			}
			var propsNode = resolved.get("properties");
			if(propsNode != null && propsNode.isObject())
				for(var e : propsNode.properties())
					props.put(e.getKey(), e.getValue());
			var reqNode = resolved.get("required");
			if(reqNode != null && reqNode.isArray())
				for(var r : reqNode)
					required.add(r.stringValue());
		}

		private JsonNode resolve(JsonNode node) {
			var current = node;
			int guard = 0;
			while(current != null && current.isObject() && current.has("$ref") && guard++ < 50) {
				var ref = current.get("$ref").stringValue();
				if(!ref.startsWith("#/"))
					throw new IllegalArgumentException("Unsupported external OpenAPI $ref: "+ref);
				var target = spec;
				for(var part : ref.substring(2).split("/")) {
					var key = part.replace("~1", "/").replace("~0", "~");
					target = target.path(key);
				}
				current = target;
			}
			return current;
		}

		private JsonNode resolveSchema(JsonNode schema) {
			if(schema == null || schema.isMissingNode() || schema.isNull())
				return schema;
			return resolve(schema);
		}

		private String mapSchema(JsonNode rawSchema, String contextName) {
			if(rawSchema == null || rawSchema.isMissingNode() || rawSchema.isNull())
				return "JsonNode";
			if(rawSchema.isObject() && rawSchema.has("$ref")) {
				var ref = rawSchema.get("$ref").stringValue();
				if(ref.startsWith("#/components/schemas/")) {
					if(refToType.containsKey(ref))
						return refToType.get(ref);
					var refName = ref.substring("#/components/schemas/".length());
					var className = uniqueModelName(RestNaming.modelClassName(refName));
					var resolved = resolveSchema(rawSchema);
					if(isObjectSchema(resolved)) {
						refToType.put(ref, className);
						generateObjectModel(className, resolved);
						return className;
					}
					var type = mapResolvedSchema(resolved, contextName);
					refToType.put(ref, type);
					return type;
				}
			}
			return mapResolvedSchema(resolveSchema(rawSchema), contextName);
		}

		private String mapResolvedSchema(JsonNode schema, String contextName) {
			if(schema == null || schema.isMissingNode() || schema.isNull())
				return "JsonNode";
			if(schema.has("oneOf") || schema.has("anyOf"))
				return "JsonNode";
			if(schema.has("allOf") || isObjectSchema(schema)) {
				if(isObjectSchema(schema)) {
					var collected = collectObject(schema);
					if(collected.properties().isEmpty()) {
						var additional = schema.get("additionalProperties");
						if(additional != null && !additional.isNull() && !additional.isBoolean())
							return "Map<String, "+mapSchema(additional, contextName+"Value")+">";
						return "Map<String, JsonNode>";
					}
					var className = uniqueModelName(RestNaming.modelClassName(contextName));
					generateObjectModel(className, schema);
					return className;
				}
				return "JsonNode";
			}
			var type = text(schema, "type");
			if("array".equals(type) || schema.has("items")) {
				var item = schema.get("items");
				var itemType = mapSchema(item, contextName + "Item");
				return "List<"+itemType+">";
			}
			if("object".equals(type)) {
				var additional = schema.get("additionalProperties");
				if(additional != null && !additional.isNull() && !additional.isBoolean())
					return "Map<String, "+mapSchema(additional, contextName+"Value")+">";
				return "Map<String, JsonNode>";
			}
			if(type == null) {
				if(schema.has("enum")) {
					var enumType = text(schema, "type");
					if("boolean".equals(enumType)) return "Boolean";
					if("integer".equals(enumType)) return "Long";
					return "String";
				}
				if(schema.has("properties")) {
					var className = uniqueModelName(RestNaming.modelClassName(contextName));
					generateObjectModel(className, schema);
					return className;
				}
				return "JsonNode";
			}
			var format = text(schema, "format");
			return switch(type) {
				case "string" -> switch(format == null ? "" : format) {
					case "date-time" -> "Instant";
					case "date" -> "LocalDate";
					case "binary", "byte" -> "byte[]";
					default -> "String";
				};
				case "integer" -> "Long";
				case "number" -> "Double";
				case "boolean" -> "Boolean";
				default -> "JsonNode";
			};
		}

		private boolean isObjectSchema(JsonNode schema) {
			if(schema == null || !schema.isObject())
				return false;
			if(schema.has("properties") || schema.has("allOf"))
				return true;
			return "object".equals(text(schema, "type"));
		}

		private boolean isBinary(JsonNode schema) {
			var resolved = resolveSchema(schema);
			return resolved != null && "string".equals(text(resolved, "type"))
				&& "binary".equals(text(resolved, "format"));
		}

		private void generateObjectModel(String className, JsonNode schema) {
			if(models.stream().anyMatch(m -> m.getName().equals(className)))
				return;
			usedModelNames.add(className);
			var collected = collectObject(schema);
			var usedFields = new LinkedHashSet<String>();
			var fields = new ArrayList<RestField>();
			for(var entry : collected.properties().entrySet()) {
				var rawName = entry.getKey();
				var prop = resolveSchema(entry.getValue());
				var javaName = uniqueName(RestNaming.javaName(rawName), usedFields);
				var type = mapSchema(prop, className+RestNaming.pascal(javaName));
				type = pageRefType(className, rawName, type, collected);
				var description = RestNaming.safeJavadoc(text(prop, "description"));
				fields.add(new RestField(rawName, javaName, type,
					collected.required().contains(rawName), description));
			}
			models.add(new RestModelClass(className, packageSuffix,
				RestNaming.safeJavadoc(text(schema, "description")), List.copyOf(fields)));
		}

		private String pageRefType(String className, String rawName, String type,
				CollectedObject collected) {
			var normalizedClass = className.toLowerCase(Locale.ROOT);
			var hasTitle = collected.properties().containsKey("title");
			if(("title".equals(rawName) || "canonicaltitle".equals(rawName)
					|| "canonical_title".equals(rawName) || "matchedTitle".equals(rawName)
					|| "matched_title".equals(rawName)) && "String".equals(type)) {
				if(!normalizedClass.endsWith("license"))
					return requestModel ? "MWRef" : "PageTitle";
			}
			if("key".equals(rawName) && "String".equals(type)
					&& hasTitle && !normalizedClass.endsWith("license"))
				return requestModel ? "MWRef" : "PageTitle";
			if(("id".equals(rawName) || "pageid".equals(rawName)
					|| "pageId".equals(rawName) || "page_id".equals(rawName))
					&& "Long".equals(type)) {
				var pageModel = "pageid".equals(rawName) || "pageId".equals(rawName)
					|| "page_id".equals(rawName)
					|| (hasTitle && !normalizedClass.endsWith("license"));
				if(pageModel)
					return requestModel ? "MWRef" : "PageId";
			}
			if(("pageids".equals(rawName) || "pageIds".equals(rawName)
					|| "page_ids".equals(rawName)) && "List<Long>".equals(type))
				return requestModel ? "List<MWRef>" : "List<PageId>";
			return type;
		}

		private String uniqueModelName(String base) {
			var name = base;
			int i = 2;
			while(usedModelNames.contains(name))
				name = base + i++;
			return name;
		}

		private String uniqueOperationName(String base) {
			var name = base;
			int i = 2;
			while(!usedOperationNames.add(name))
				name = base + i++;
			return name;
		}

		private String uniqueName(String base, Set<String> used) {
			var name = base;
			int i = 2;
			while(!used.add(name))
				name = base + i++;
			return name;
		}
	}
}
