package com.marvvinekk.movingday.core.plan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlanValidator {
    public interface RuntimeView {
        boolean isModLoaded(String namespace);

        boolean itemExists(String id);

        boolean blockExists(String id);

        boolean tagExists(String id);
    }

    public record Result(Plan effectivePlan, List<Problem> problems) {
        public boolean hasErrors() {
            return problems.stream().anyMatch(Problem::isError);
        }
    }

    private PlanValidator() {
    }

    public static Result validate(Plan plan, RuntimeView view) {
        List<Problem> problems = new ArrayList<>();
        List<LeavingEntry> effective = new ArrayList<>();
        Map<Match, Integer> firstIndex = new HashMap<>();
        PlanIndex index = new PlanIndex(plan);

        for (int i = 0; i < plan.leaving().size(); i++) {
            LeavingEntry e = plan.leaving().get(i);
            String path = "leaving[" + i + "]";
            Match m = e.match();

            Integer first = firstIndex.putIfAbsent(m, i);
            if (first != null) {
                problems.add(Problem.error(path + ".match", "movingday.plan.problem.duplicate_match", m.toString(),
                        "leaving[" + first + "]"));
                continue;
            }

            switch (m.kind()) {
                case MOD:
                    if (!view.isModLoaded(m.value())) {
                        problems.add(Problem.warning(path + ".match", "movingday.plan.problem.unknown_mod", m.value()));
                    }
                    break;
                case ITEM:
                    if (!view.itemExists(m.value())) {
                        problems.add(Problem.warning(path + ".match", "movingday.plan.problem.unknown_item", m.value()));
                    }
                    break;
                case BLOCK:
                    if (!view.blockExists(m.value())) {
                        problems.add(Problem.warning(path + ".match", "movingday.plan.problem.unknown_block", m.value()));
                    }
                    break;
                case TAG:
                    if (!view.tagExists(m.value())) {
                        problems.add(Problem.warning(path + ".match", "movingday.plan.problem.unknown_tag", m.value()));
                    }
                    break;
                default:
                    throw new IllegalStateException();
            }

            if (e.removedIn() != null && plan.pack() != null && plan.pack().version() != null
                    && Versions.compare(plan.pack().version(), e.removedIn()) >= 0) {
                problems.add(Problem.warning(path + ".removedIn", "movingday.plan.problem.already_removed",
                        e.removedIn(), plan.pack().version()));
            }

            LeavingEntry eff = e;
            if (e.effectiveItems() == ItemAction.SWAP) {
                String r = e.replacement();
                if (r == null || !view.itemExists(r)) {
                    problems.add(Problem.error(path + ".replacement", "movingday.plan.problem.replacement_unknown",
                            String.valueOf(r)));
                    eff = e.withItems(ItemAction.PARCEL);
                } else if (index.forItem(r, null) != null) {
                    problems.add(Problem.error(path + ".replacement", "movingday.plan.problem.replacement_leaving", r));
                    eff = e.withItems(ItemAction.PARCEL);
                }
            }
            effective.add(eff);
        }

        for (int i = 0; i < plan.leaving().size(); i++) {
            LeavingEntry e = plan.leaving().get(i);
            if (e.match().kind() == Match.Kind.MOD) {
                continue;
            }
            LeavingEntry mod = index.forNamespace(e.match().namespace());
            if (mod != null && mod != e && (mod.items() != e.items() || mod.blocks() != e.blocks())) {
                problems.add(Problem.info("leaving[" + i + "].match", "movingday.plan.problem.overrides",
                        e.match().toString(), mod.match().toString()));
            }
        }

        if (plan.remote() != null && !RemoteUrls.isHttps(plan.remote().url())) {
            problems.add(Problem.error("remote.url", "movingday.plan.problem.not_https", plan.remote().url()));
        }
        return new Result(plan.withLeaving(effective), List.copyOf(problems));
    }
}
