package com.ssafy.bu0305.batch.tasklet;

import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.BriefingSelection;

import lombok.RequiredArgsConstructor;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.*;

@Component
@RequiredArgsConstructor
public class PrepareBriefingTasklet implements Tasklet {

    private final BriefingMapper mapper;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        var step = contribution.getStepExecution();
        var header = collected(mapper, step);
        long id = header.briefingId();
        var candidates = mapper.findCandidates(id);
        require(candidates.size() <= header.fetchedCount());
        var selected = BriefingSelection.select(candidates, header.cutoffAt());
        var byRegion = selected.stream().collect(Collectors.groupingBy(BriefingArticle::regionCode,
                TreeMap::new, Collectors.toList()));
        var regions = byRegion.entrySet().stream().map(entry -> new BriefingRegion(id, entry.getKey(),
                entry.getValue().getFirst().regionName(), entry.getValue().size(), BriefingRegion.Mode.PENDING,
                null, null)).toList();
        for (var previous : mapper.findRegions(id)) {
            var rows = byRegion.get(previous.regionCode());
            require(rows != null && rows.size() == previous.articleCount()
                    && rows.getFirst().regionName().equals(previous.regionName()));
        }
        mapper.resetRanks(id);
        selected.forEach(mapper::rankArticle);
        regions.forEach(mapper::insertRegion);
        mapper.setArticleCount(id, selected.size());

        step.getExecutionContext().putString(REGIONS, codes(regions));
        step.getExecutionContext().putInt(ARTICLES, selected.size());
        return RepeatStatus.FINISHED;
    }
}
