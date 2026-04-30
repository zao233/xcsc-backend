package com.atcdi.xcsc.service.impl;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoShotMaterialDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IVideoCreationService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class VideoCreationServiceImpl implements IVideoCreationService {
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int DEFAULT_SHOT_DURATION = 5;
    private static final int MAX_SHOT_COUNT = 20;
    private static final Set<String> VIDEO_TYPES = new LinkedHashSet<>(Arrays.asList(
            "mp4", "mov", "avi", "mkv", "flv", "wmv", "webm", "m4v", "mpeg", "mpg"
    ));

    @Value("${ai.url_storyboard:}")
    private String storyboardUrl;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private IFilePathMappingService filePathMappingService;

    @Autowired
    private AnnotationFileComponent annotationFileComponent;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public List<VideoShotDto> generateStoryboard(VideoStoryboardRequest request) {
        String script = request == null ? null : request.getScript();
        if (isBlank(script)) {
            return Collections.emptyList();
        }

        List<VideoShotDto> modelShots = requestStoryboardFromModel(request);
        if (CollectionUtils.isNotEmpty(modelShots)) {
            return normalizeShots(modelShots, request);
        }
        return buildFallbackStoryboard(request);
    }

    @Override
    public List<VideoShotDto> searchAssets(VideoAssetSearchRequest request) {
        if (request == null || CollectionUtils.isEmpty(request.getShots())) {
            return Collections.emptyList();
        }

        int topK = clamp(request.getTopK(), DEFAULT_TOP_K, 1, MAX_TOP_K);
        List<VideoShotDto> result = new ArrayList<>();
        for (VideoShotDto shot : request.getShots()) {
            if (shot == null) {
                continue;
            }
            VideoShotDto copy = copyShot(shot);
            String query = firstNonBlank(copy.getSearchQuery(), copy.getVisualDescription(), copy.getText());
            if (isBlank(query)) {
                copy.setCandidates(Collections.emptyList());
                copy.setSelectedMaterialId(null);
                result.add(copy);
                continue;
            }

            List<Long> rankedIds = annotationFileComponent.requestAiSearchIds(query, null);
            List<VideoShotMaterialDto> candidates = resolveVideoCandidates(rankedIds, topK);
            copy.setCandidates(candidates);
            copy.setSelectedMaterialId(candidates.isEmpty() ? null : candidates.get(0).getId());
            result.add(copy);
        }
        return result;
    }

    private List<VideoShotDto> requestStoryboardFromModel(VideoStoryboardRequest request) {
        if (isBlank(storyboardUrl)) {
            return Collections.emptyList();
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("script", request.getScript());
            payload.put("targetShotCount", request.getTargetShotCount());
            payload.put("defaultDuration", request.getDefaultDuration());
            payload.put("responseFormat", "json");

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Object response = restTemplate.postForObject(storyboardUrl, new HttpEntity<>(payload, headers), Object.class);
            return parseStoryboardResponse(response);
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    private List<VideoShotDto> parseStoryboardResponse(Object response) {
        Object shotsObj = unwrapData(response);
        if (shotsObj instanceof Map<?, ?> map) {
            Object shots = map.get("shots");
            if (shots == null) {
                shots = map.get("data");
            }
            shotsObj = shots == null ? shotsObj : shots;
        }
        if (shotsObj instanceof String text) {
            try {
                Object parsed = objectMapper.readValue(text, Object.class);
                return parseStoryboardResponse(parsed);
            } catch (Exception ignored) {
                return Collections.emptyList();
            }
        }
        if (!(shotsObj instanceof List<?>)) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.convertValue(shotsObj, new TypeReference<List<VideoShotDto>>() {});
        } catch (IllegalArgumentException e) {
            return Collections.emptyList();
        }
    }

    private Object unwrapData(Object response) {
        if (response instanceof Map<?, ?> map && map.containsKey("data")) {
            return map.get("data");
        }
        return response;
    }

    private List<VideoShotDto> normalizeShots(List<VideoShotDto> shots, VideoStoryboardRequest request) {
        int defaultDuration = clamp(request.getDefaultDuration(), DEFAULT_SHOT_DURATION, 1, 30);
        List<VideoShotDto> result = new ArrayList<>();
        int index = 1;
        for (VideoShotDto shot : shots) {
            if (shot == null) {
                continue;
            }
            String text = cleanText(shot.getText());
            String visualDescription = cleanText(firstNonBlank(shot.getVisualDescription(), text));
            String searchQuery = cleanSearchQuery(firstNonBlank(shot.getSearchQuery(), visualDescription, text));
            if (isBlank(text) && isBlank(searchQuery)) {
                continue;
            }
            VideoShotDto normalized = new VideoShotDto();
            normalized.setShotNo(index++);
            normalized.setText(text);
            normalized.setVisualDescription(visualDescription);
            normalized.setSearchQuery(searchQuery);
            normalized.setDuration(clamp(shot.getDuration(), defaultDuration, 1, 30));
            result.add(normalized);
            if (result.size() >= MAX_SHOT_COUNT) {
                break;
            }
        }
        return result;
    }

    private List<VideoShotDto> buildFallbackStoryboard(VideoStoryboardRequest request) {
        String script = cleanText(request.getScript());
        int targetShotCount = clamp(request.getTargetShotCount(), 0, 0, MAX_SHOT_COUNT);
        int defaultDuration = clamp(request.getDefaultDuration(), DEFAULT_SHOT_DURATION, 1, 30);
        List<String> parts = splitScript(script, targetShotCount);
        List<VideoShotDto> shots = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            VideoShotDto shot = new VideoShotDto();
            shot.setShotNo(i + 1);
            shot.setText(part);
            shot.setVisualDescription(part);
            shot.setSearchQuery(cleanSearchQuery(part));
            shot.setDuration(defaultDuration);
            shots.add(shot);
        }
        return shots;
    }

    private List<String> splitScript(String script, int targetShotCount) {
        if (isBlank(script)) {
            return Collections.emptyList();
        }
        List<String> parts = Arrays.stream(script.split("(?<=[。！？!?；;])\\s*|\\r?\\n+"))
                .map(this::cleanText)
                .filter(s -> !isBlank(s))
                .collect(Collectors.toList());

        if (parts.size() <= 1) {
            parts = splitByLength(script, 80);
        }
        if (targetShotCount > 0 && parts.size() > targetShotCount) {
            parts = mergeToTargetCount(parts, targetShotCount);
        }
        if (parts.size() > MAX_SHOT_COUNT) {
            parts = mergeToTargetCount(parts, MAX_SHOT_COUNT);
        }
        return parts;
    }

    private List<String> splitByLength(String text, int length) {
        List<String> parts = new ArrayList<>();
        String clean = cleanText(text);
        for (int i = 0; i < clean.length(); i += length) {
            parts.add(clean.substring(i, Math.min(clean.length(), i + length)));
        }
        return parts;
    }

    private List<String> mergeToTargetCount(List<String> parts, int targetCount) {
        if (parts.size() <= targetCount) {
            return parts;
        }
        List<String> merged = new ArrayList<>();
        int total = parts.size();
        for (int i = 0; i < targetCount; i++) {
            int start = i * total / targetCount;
            int end = (i + 1) * total / targetCount;
            merged.add(String.join("", parts.subList(start, Math.max(start + 1, end))));
        }
        return merged;
    }

    private List<VideoShotMaterialDto> resolveVideoCandidates(List<Long> rankedIds, int topK) {
        if (CollectionUtils.isEmpty(rankedIds)) {
            return Collections.emptyList();
        }
        List<Long> distinctIds = rankedIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<FilePathMapping> visibleFiles = filePathMappingService.selectFileListByFileIds(new FilePathMapping(), distinctIds);
        Map<Long, FilePathMapping> fileMap = new LinkedHashMap<>();
        for (FilePathMapping file : visibleFiles) {
            if (file != null) {
                fileMap.put(file.getId(), file);
            }
        }

        List<VideoShotMaterialDto> candidates = new ArrayList<>();
        for (Long id : distinctIds) {
            FilePathMapping file = fileMap.get(id);
            if (!isVideo(file)) {
                continue;
            }
            candidates.add(toMaterialDto(file));
            if (candidates.size() >= topK) {
                break;
            }
        }
        return candidates;
    }

    private boolean isVideo(FilePathMapping file) {
        if (file == null) {
            return false;
        }
        String type = file.getFileType();
        if (!isBlank(type) && VIDEO_TYPES.contains(type.toLowerCase(Locale.ROOT))) {
            return true;
        }
        String path = firstNonBlank(file.getMinioPath(), file.getLocalPath(), file.getFileName());
        String ext = extension(path);
        return VIDEO_TYPES.contains(ext);
    }

    private VideoShotMaterialDto toMaterialDto(FilePathMapping file) {
        VideoShotMaterialDto dto = new VideoShotMaterialDto();
        dto.setId(file.getId());
        dto.setFileName(file.getFileName());
        dto.setMinioPath(file.getMinioPath());
        dto.setCoverPath(file.getCoverPath());
        dto.setFileType(file.getFileType());
        dto.setFileResolution(file.getFileResolution());
        dto.setFileSize(file.getFileSize());
        dto.setScore(null);
        return dto;
    }

    private VideoShotDto copyShot(VideoShotDto shot) {
        VideoShotDto copy = new VideoShotDto();
        copy.setShotNo(shot.getShotNo());
        copy.setText(shot.getText());
        copy.setVisualDescription(shot.getVisualDescription());
        copy.setSearchQuery(shot.getSearchQuery());
        copy.setDuration(shot.getDuration());
        copy.setSelectedMaterialId(shot.getSelectedMaterialId());
        return copy;
    }

    private String cleanSearchQuery(String text) {
        String clean = cleanText(text)
                .replaceAll("[，。！？；：、,.!?;:\\\\\"'“”‘’（）()【】\\[\\]{}<>《》]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (clean.length() > 80) {
            return clean.substring(0, 80);
        }
        return clean;
    }

    private String cleanText(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private String extension(String path) {
        if (isBlank(path)) {
            return "";
        }
        int queryIndex = path.indexOf('?');
        String cleanPath = queryIndex >= 0 ? path.substring(0, queryIndex) : path;
        int dotIndex = cleanPath.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == cleanPath.length() - 1) {
            return "";
        }
        return cleanPath.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private int clamp(Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        return Math.max(min, Math.min(max, result));
    }

    private boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (!isBlank(value)) {
                return value;
            }
        }
        return "";
    }
}
