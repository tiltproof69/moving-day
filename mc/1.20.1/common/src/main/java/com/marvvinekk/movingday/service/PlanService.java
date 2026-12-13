package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.Plan;
import com.marvvinekk.movingday.core.plan.PlanIndex;
import com.marvvinekk.movingday.core.plan.PlanMerger;
import com.marvvinekk.movingday.core.plan.PlanReader;
import com.marvvinekk.movingday.core.plan.PlanValidator;
import com.marvvinekk.movingday.core.plan.PlanWriter;
import com.marvvinekk.movingday.core.plan.Problem;
import com.marvvinekk.movingday.core.remote.RemotePlanFetcher;
import com.marvvinekk.movingday.core.remote.RemotePlanService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;

/** Local plan + optional remote plan → validated effective plan → index (SPEC 4.1, 4.2, 4.8). */
public final class PlanService implements AutoCloseable {
    private final MinecraftServer server;
    private final Path planFile;
    private final RemotePlanFetcher fetcher;

    private Plan local = Plan.EMPTY;
    private List<Problem> readProblems = List.of();
    private RemotePlanFetcher.Outcome remote;
    private PlanValidator.Result validated = new PlanValidator.Result(Plan.EMPTY, List.of());
    private PlanIndex index = new PlanIndex(Plan.EMPTY);
    private RemotePlanService remoteService;
    private String remoteUrl;
    private Plan testOverride;
    private Set<String> namespaces;
    private long revision;

    public PlanService(MinecraftServer server, Path configDir) {
        this.server = server;
        this.planFile = configDir.resolve("plan.json");
        this.fetcher = new RemotePlanFetcher(configDir.resolve("remote-cache.json"),
                MovingDay.platform().modVersion(), RemotePlanFetcher.httpTransport());
    }

    public Path file() {
        return planFile;
    }

    /** Reads plan.json (creating a commented-free template if missing) and re-validates. */
    public synchronized void load() {
        try {
            if (!Files.exists(planFile)) {
                Files.createDirectories(planFile.getParent());
                Files.writeString(planFile, PlanWriter.template(), StandardCharsets.UTF_8);
            }
            PlanReader.Result r = PlanReader.read(Files.readString(planFile, StandardCharsets.UTF_8), LeavingEntry.LOCAL);
            local = r.plan();
            readProblems = r.problems();
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot read {}", planFile, e);
            readProblems = List.of(Problem.error("", "movingday.plan.problem.json_syntax", e.toString()));
        }
        for (Problem p : readProblems) {
            MovingDay.LOG.warn("Moving Day plan: {} {} {}", p.path(), p.key(), p.args());
        }
        startRemote();
        recompute();
    }

    private void startRemote() {
        String url = local.remote() == null ? null : local.remote().url();
        if (Objects.equals(url, remoteUrl) && remoteService != null) {
            return;
        }
        if (remoteService != null) {
            remoteService.close();
            remoteService = null;
        }
        remoteUrl = url;
        remote = null;
        if (url != null) {
            // Use the cache immediately; the background fetch replaces it when it arrives.
            RemotePlanFetcher.Outcome cached = fetcher.readCache(url, null);
            if (cached.plan() != null) {
                remote = cached;
            }
            remoteService = new RemotePlanService(fetcher, url, local.remote().refreshHours(), this::onRemote);
        }
    }

    private void onRemote(RemotePlanFetcher.Outcome outcome) {
        server.execute(() -> {
            synchronized (this) {
                if (outcome.failure() != null) {
                    MovingDay.LOG.warn("Moving Day: remote plan {}: {} (using {})", remoteUrl, outcome.failure(),
                            outcome.source().name().toLowerCase(java.util.Locale.ROOT));
                }
                if (outcome.plan() != null || remote == null) {
                    remote = outcome;
                }
                recompute();
            }
        });
    }

    public void refreshRemoteNow() {
        if (remoteService != null && remoteUrl != null) {
            remoteService.refreshNow(fetcher, remoteUrl, this::onRemote);
        }
    }

    public synchronized void recompute() {
        Plan merged = testOverride != null ? testOverride
                : PlanMerger.merge(local, remote == null ? null : remote.plan());
        validated = PlanValidator.validate(merged, new RuntimeView());
        index = new PlanIndex(validated.effectivePlan());
        revision++;
    }

    /** GameTests install a plan directly (never written to disk). */
    public synchronized void setTestOverride(Plan plan) {
        testOverride = plan;
        recompute();
    }

    public synchronized Plan local() {
        return local;
    }

    public synchronized void saveLocal(Plan plan) throws IOException {
        PlanWriter.write(planFile, plan);
        local = plan;
        readProblems = List.of();
        startRemote();
        recompute();
    }

    public synchronized PlanIndex index() {
        return index;
    }

    public synchronized Plan effective() {
        return validated.effectivePlan();
    }

    /** Change counter: auto mode re-scans chunks when the plan changed. */
    public synchronized long revision() {
        return revision;
    }

    public synchronized List<Problem> problems() {
        List<Problem> all = new ArrayList<>(readProblems);
        if (remote != null) {
            all.addAll(remote.problems());
        }
        all.addAll(validated.problems());
        return all;
    }

    public synchronized RemotePlanFetcher.Outcome remote() {
        return remote;
    }

    public synchronized String remoteUrl() {
        return remoteUrl;
    }

    @Override
    public synchronized void close() {
        if (remoteService != null) {
            remoteService.close();
            remoteService = null;
        }
    }

    private Set<String> namespaces() {
        if (namespaces == null) {
            Set<String> s = new HashSet<>();
            BuiltInRegistries.ITEM.keySet().forEach(k -> s.add(k.getNamespace()));
            BuiltInRegistries.BLOCK.keySet().forEach(k -> s.add(k.getNamespace()));
            BuiltInRegistries.ENTITY_TYPE.keySet().forEach(k -> s.add(k.getNamespace()));
            namespaces = s;
        }
        return namespaces;
    }

    private final class RuntimeView implements PlanValidator.RuntimeView {
        @Override
        public boolean isModLoaded(String namespace) {
            return MovingDay.platform().isModLoaded(namespace) || namespaces().contains(namespace);
        }

        @Override
        public boolean itemExists(String id) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            return rl != null && BuiltInRegistries.ITEM.containsKey(rl);
        }

        @Override
        public boolean blockExists(String id) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            return rl != null && BuiltInRegistries.BLOCK.containsKey(rl);
        }

        @Override
        public boolean tagExists(String id) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            return rl != null && (BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, rl)).isPresent()
                    || BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, rl)).isPresent());
        }
    }
}
