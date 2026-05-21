package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoComposeRequest;
import com.atcdi.xcsc.domain.video.VideoComposeShotRequest;
import com.atcdi.xcsc.domain.video.VideoComposeTaskDto;
import com.atcdi.xcsc.domain.video.VideoCreationResult;
import com.atcdi.xcsc.domain.video.VideoCreationTask;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoShotMaterialDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.mapper.VideoCreationResultMapper;
import com.atcdi.xcsc.mapper.VideoCreationTaskMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.service.IVideoCreationService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import com.atcdi.xcsc.util.MinioConfig;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import jakarta.annotation.PreDestroy;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class VideoCreationServiceImpl implements IVideoCreationService {
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int MAX_SHOT_COUNT = 20;
    private static final int OUTPUT_WIDTH = 1920;
    private static final int OUTPUT_HEIGHT = 1080;
    private static final int DEFAULT_OUTPUT_FRAME_RATE = 30;
    private static final int DEFAULT_CRF = 18;
    private static final long DEFAULT_FFMPEG_TIMEOUT_MINUTES = 480L;
    private static final String SEARCH_MODE_KEYWORD = "keyword";
    private static final String SEARCH_MODE_MILVUS = "milvus";
    private static final String COMPOSER_SCRIPT_RESOURCE = "scripts/video_compose_ffmpeg.py";
    private static final String TASK_PENDING = "PENDING";
    private static final String TASK_RUNNING = "RUNNING";
    private static final String TASK_SUCCESS = "SUCCESS";
    private static final String TASK_FAILED = "FAILED";
    private static final Set<String> VIDEO_TYPES = new LinkedHashSet<>(Arrays.asList(
            "mp4", "mov", "mkv", "avi", "flv", "wmv", "webm", "m4v"
    ));

    @Value("${ai.url_split_storyboard:}")
    private String splitStoryboardUrl;

    @Value("${ai.url_extract_tags:}")
    private String extractTagsUrl;

    @Value("${video-creation.output-bucket:}")
    private String videoCreationOutputBucket;

    @Value("${video-creation.python-bin:python}")
    private String pythonBin;

    @Value("${video-creation.ffmpeg-bin:}")
    private String ffmpegBin;

    @Value("${video-creation.ffprobe-bin:}")
    private String ffprobeBin;

    @Value("${video-creation.compose-script:}")
    private String composeScriptPath;

    @Value("${video-creation.crf:18}")
    private Integer composeCrf;

    @Value("${video-creation.preset:slow}")
    private String composePreset;

    @Value("${video-creation.timeout-minutes:480}")
    private Long composeTimeoutMinutes;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private MinioClient minioClient;

    @Autowired
    private MinioConfig minioConfig;

    @Autowired
    private VideoCreationTaskMapper videoCreationTaskMapper;

    @Autowired
    private VideoCreationResultMapper videoCreationResultMapper;

    @Autowired
    private FolderPathMapper folderPathMapper;

    @Autowired
    private IFolderPathService folderPathService;

    @Autowired
    private IFilePathMappingService filePathMappingService;

    @Autowired
    private AnnotationFileComponent annotationFileComponent;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, VideoComposeTaskDto> composeTasks = new ConcurrentHashMap<>();
    private final ExecutorService composeExecutor = Executors.newFixedThreadPool(2);

    @Override
    public List<VideoShotDto> generateStoryboard(VideoStoryboardRequest request) {
        String script = request == null ? null : request.getScript();
        if (isBlank(script)) {
            return Collections.emptyList();
        }

        List<VideoShotDto> modelShots = requestStoryboardFromModel(request);
        List<VideoShotDto> normalizedShots = normalizeShots(modelShots);
        if (CollectionUtils.isEmpty(normalizedShots)) {
            throw new IllegalStateException("分镜拆分模型未返回有效分镜");
        }
        return normalizedShots;
    }

    @Override
    public List<String> extractTags(VideoShotDto shot) {
        String text = shot == null ? null : shot.getText();
        if (isBlank(text)) {
            throw new IllegalArgumentException("分镜文案不能为空");
        }
        return requestTagsFromModel(text);
    }

    @Override
    public List<VideoShotDto> searchAssets(VideoAssetSearchRequest request) {
        if (request == null || CollectionUtils.isEmpty(request.getShots())) {
            return Collections.emptyList();
        }

        int topK = clamp(request.getTopK(), DEFAULT_TOP_K, 1, MAX_TOP_K);
        String searchMode = resolveAssetSearchMode(request.getSearchMode());
        List<VideoShotDto> result = new ArrayList<>();
        for (VideoShotDto shot : request.getShots()) {
            if (shot == null) {
                continue;
            }
            VideoShotDto copy = copyShot(shot);
            if (isBlank(copy.getFolderId())) {
                throw new IllegalArgumentException("分镜素材匹配必须选择文件夹");
            }
            String query = joinTags(copy.getTags());
            if (isBlank(query)) {
                copy.setCandidates(Collections.emptyList());
                copy.setSelectedMaterialId(null);
                result.add(copy);
                continue;
            }

            List<VideoShotMaterialDto> candidates = SEARCH_MODE_MILVUS.equals(searchMode)
                    ? resolveVideoCandidatesByMilvus(query, topK, copy)
                    : resolveVideoCandidatesByTags(query, topK, copy);
            copy.setCandidates(candidates);
            copy.setSelectedMaterialId(candidates.isEmpty() ? null : candidates.get(0).getId());
            result.add(copy);
        }
        return result;
    }

    @Override
    public VideoComposeTaskDto composeVideo(VideoComposeRequest request) {
        List<ComposeSegment> segments = resolveComposeSegments(request);
        String taskId = UUID.randomUUID().toString().replace("-", "");
        String username = currentUsername();
        String outputFolderId = resolveOutputFolderId(request, segments);
        String title = normalizeTitle(request == null ? null : request.getTitle());
        String resolution = outputResolution();
        VideoComposeTaskDto task = newTask(taskId, title);
        composeTasks.put(taskId, task);
        videoCreationTaskMapper.insertVideoCreationTask(toTaskEntity(task, request, segments.size(), resolution, username));

        composeExecutor.submit(() -> runComposeTask(taskId, segments, title, username, outputFolderId));
        return task;
    }

    @Override
    public VideoComposeTaskDto getComposeTask(String taskId) {
        if (isBlank(taskId)) {
            return null;
        }
        VideoCreationTask dbTask = videoCreationTaskMapper.selectVideoCreationTaskByTaskId(taskId);
        if (dbTask != null) {
            if (isRunningStatus(dbTask.getStatus()) && !composeTasks.containsKey(taskId)) {
                dbTask.setStatus(TASK_FAILED);
                dbTask.setProgress(100);
                dbTask.setMessage("task interrupted");
                dbTask.setErrorMessage("task interrupted by server restart");
                dbTask.setUpdateBy(currentUsername());
                dbTask.setUpdateTime(new Date());
                videoCreationTaskMapper.updateVideoCreationTask(dbTask);
            }
            VideoComposeTaskDto dto = toTaskDto(dbTask);
            composeTasks.put(taskId, dto);
            return dto;
        }
        return composeTasks.get(taskId);
    }

    @Override
    public VideoCreationResult getComposeResult(Long id) {
        if (id == null || id <= 0) {
            return null;
        }
        return videoCreationResultMapper.selectVideoCreationResultById(id);
    }

    @PreDestroy
    public void shutdownComposeExecutor() {
        composeExecutor.shutdown();
    }

    private List<ComposeSegment> resolveComposeSegments(VideoComposeRequest request) {
        if (request == null || CollectionUtils.isEmpty(request.getShots())) {
            throw new IllegalArgumentException("shots不能为空");
        }
        List<VideoComposeShotRequest> validShots = request.getShots().stream()
                .filter(shot -> shot != null && shot.getMaterialId() != null && shot.getMaterialId() > 0)
                .collect(Collectors.toList());
        if (validShots.isEmpty()) {
            throw new IllegalArgumentException("请选择至少一个视频素材");
        }

        List<Long> materialIds = validShots.stream()
                .map(VideoComposeShotRequest::getMaterialId)
                .distinct()
                .collect(Collectors.toList());
        List<FilePathMapping> materials = filePathMappingService.selectFileListByFileIds(new FilePathMapping(), materialIds);
        Map<Long, FilePathMapping> materialMap = new LinkedHashMap<>();
        for (FilePathMapping material : materials) {
            if (material != null && material.getId() > 0) {
                materialMap.put(material.getId(), material);
            }
        }

        List<ComposeSegment> segments = new ArrayList<>();
        for (VideoComposeShotRequest shot : validShots) {
            FilePathMapping material = materialMap.get(shot.getMaterialId());
            if (material == null) {
                throw new IllegalArgumentException("素材不存在或当前用户无权访问：" + shot.getMaterialId());
            }
            if (!isVideo(material)) {
                throw new IllegalArgumentException("所选素材不是视频文件：" + shot.getMaterialId());
            }
            ComposeSegment segment = new ComposeSegment();
            segment.shotNo = shot.getShotNo();
            segment.material = material;
            segments.add(segment);
        }
        return segments;
    }

    private VideoComposeTaskDto newTask(String taskId, String title) {
        Date now = new Date();
        VideoComposeTaskDto task = new VideoComposeTaskDto();
        task.setTaskId(taskId);
        task.setStatus(TASK_PENDING);
        task.setProgress(0);
        task.setMessage("waiting");
        task.setCreateTime(now);
        task.setUpdateTime(now);
        return task;
    }

    private VideoCreationTask toTaskEntity(VideoComposeTaskDto dto, VideoComposeRequest request, int shotCount,
                                           String resolution, String username) {
        VideoCreationTask entity = new VideoCreationTask();
        entity.setTaskId(dto.getTaskId());
        entity.setTitle(normalizeTitle(request == null ? null : request.getTitle()));
        entity.setStatus(dto.getStatus());
        entity.setProgress(dto.getProgress());
        entity.setMessage(dto.getMessage());
        entity.setRequestJson(toJson(request));
        entity.setShotCount(shotCount);
        entity.setResolution(firstNonBlank(resolution, "original"));
        entity.setCreateBy(username);
        entity.setCreateTime(dto.getCreateTime());
        entity.setUpdateBy(username);
        entity.setUpdateTime(dto.getUpdateTime());
        return entity;
    }

    private VideoComposeTaskDto toTaskDto(VideoCreationTask entity) {
        VideoComposeTaskDto dto = new VideoComposeTaskDto();
        dto.setTaskId(entity.getTaskId());
        dto.setStatus(entity.getStatus());
        dto.setProgress(entity.getProgress());
        dto.setMessage(entity.getMessage());
        dto.setOutputUrl(entity.getOutputUrl());
        dto.setOutputMaterialId(entity.getOutputMaterialId());
        dto.setErrorMessage(entity.getErrorMessage());
        dto.setCreateTime(entity.getCreateTime());
        dto.setUpdateTime(entity.getUpdateTime());
        return dto;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String normalizeTitle(String title) {
        String clean = cleanText(title);
        if (isBlank(clean)) {
            return "video-creation-" + System.currentTimeMillis();
        }
        clean = clean.replaceAll("[\\\\/:*?\"<>|]", "_");
        return clean.length() > 80 ? clean.substring(0, 80) : clean;
    }

    private String currentUsername() {
        try {
            return SecurityUtils.getUsername();
        } catch (Exception e) {
            return "system";
        }
    }

    private boolean isRunningStatus(String status) {
        return TASK_PENDING.equals(status) || TASK_RUNNING.equals(status);
    }

    private void runComposeTask(String taskId, List<ComposeSegment> segments,
                                String title, String username, String outputFolderId) {
        File taskDir = null;
        try {
            updateTask(taskId, TASK_RUNNING, 5, "preparing materials", null, null, null, username);
            taskDir = createTaskDir(taskId);
            List<ComposeInput> composeInputs = new ArrayList<>();
            for (int i = 0; i < segments.size(); i++) {
                ComposeSegment segment = segments.get(i);
                try {
                    File downloadedFile = downloadMaterial(segment.material, taskDir);
                    composeInputs.add(new ComposeInput(segment, downloadedFile));
                } catch (Exception downloadError) {
                    updateTask(taskId, TASK_RUNNING, null,
                            "skipping unavailable material: " + segment.material.getId(),
                            null, null, null, username);
                }
                int progress = 5 + Math.round((i + 1) * 20F / segments.size());
                updateTask(taskId, TASK_RUNNING, progress, "downloading materials", null, null, null, username);
            }
            if (composeInputs.isEmpty()) {
                throw new IllegalStateException("no materials could be downloaded for video composition");
            }

            File outputFile = new File(taskDir, "output.mp4");
            updateTask(taskId, TASK_RUNNING, 26, "standardizing videos with FFmpeg", null, null, null, username);
            ComposeProcessResult composeResult = composeVideoFiles(taskId, composeInputs, taskDir, outputFile, username);
            VideoOutputProfile outputProfile = new VideoOutputProfile(
                    composeResult.width,
                    composeResult.height,
                    composeResult.frameRate,
                    Math.round(composeResult.duration)
            );

            updateTask(taskId, TASK_RUNNING, 90, "uploading result", null, null, null, username);
            ComposeUploadResult uploadResult = uploadComposeResult(outputFile, taskId);
            updateTaskOutputLocation(taskId, uploadResult, username);
            Long resultId = registerComposeResult(taskId, uploadResult, outputFile, segments, title, username, outputFolderId, outputProfile);
            updateTask(taskId, TASK_SUCCESS, 100, "completed", uploadResult.url, null, resultId, username);
        } catch (Exception e) {
            updateTask(taskId, TASK_FAILED, 100, "failed", null, e.getMessage(), null, username);
        } finally {
            cleanupTaskDir(taskDir);
        }
    }

    private void updateTask(String taskId, String status, Integer progress, String message, String outputUrl,
                            String errorMessage, Long outputMaterialId, String username) {
        VideoComposeTaskDto task = composeTasks.get(taskId);
        if (task != null) {
            task.setStatus(status);
            if (progress != null) {
                task.setProgress(progress);
            }
            task.setMessage(message);
            task.setOutputUrl(outputUrl == null ? task.getOutputUrl() : outputUrl);
            task.setOutputMaterialId(outputMaterialId == null ? task.getOutputMaterialId() : outputMaterialId);
            task.setErrorMessage(errorMessage);
            task.setUpdateTime(new Date());
        }

        VideoCreationTask entity = new VideoCreationTask();
        entity.setTaskId(taskId);
        entity.setStatus(status);
        entity.setProgress(progress);
        entity.setMessage(message);
        entity.setOutputUrl(outputUrl);
        entity.setOutputMaterialId(outputMaterialId);
        entity.setErrorMessage(errorMessage);
        entity.setUpdateBy(username);
        entity.setUpdateTime(new Date());
        videoCreationTaskMapper.updateVideoCreationTask(entity);
    }

    private File createTaskDir(String taskId) throws Exception {
        File root = new File(System.getProperty("user.dir"), "minio_upload_temp");
        File taskDir = new File(root, "video-compose-" + taskId);
        if (!taskDir.exists() && !taskDir.mkdirs()) {
            throw new IllegalStateException("创建临时目录失败");
        }
        return taskDir;
    }

    private File downloadMaterial(FilePathMapping material, File taskDir) throws Exception {
        MinioObjectRef objectRef = parseMinioObject(firstNonBlank(material.getMinioPath(), material.getLocalPath()));
        String ext = extension(objectRef.objectName);
        if (isBlank(ext)) {
            ext = "mp4";
        }
        File target = new File(taskDir, "input-" + material.getId() + "." + ext);
        try (InputStream inputStream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(objectRef.bucket)
                .object(objectRef.objectName)
                .build())) {
            Files.copy(inputStream, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    private ComposeProcessResult composeVideoFiles(String taskId, List<ComposeInput> composeInputs,
                                                   File taskDir, File outputFile, String username) throws Exception {
        File jobFile = new File(taskDir, "compose-job.json");
        File resultFile = new File(taskDir, "compose-result.json");
        Files.writeString(jobFile.toPath(), buildComposeJobJson(composeInputs, taskDir, outputFile), StandardCharsets.UTF_8);

        List<String> command = new ArrayList<>();
        command.add(firstNonBlank(pythonBin, "python"));
        command.add(resolveComposerScript(taskDir).getAbsolutePath());
        command.add("--job");
        command.add(jobFile.getAbsolutePath());
        command.add("--result");
        command.add(resultFile.getAbsolutePath());
        command.add("--ffmpeg");
        command.add(resolveFfmpegBinary(false));
        command.add("--ffprobe");
        command.add(resolveFfmpegBinary(true));
        command.add("--crf");
        command.add(String.valueOf(resolveComposeCrf()));
        command.add("--preset");
        command.add(resolveComposePreset());
        command.add("--timeout-minutes");
        command.add(String.valueOf(resolveComposeTimeoutMinutes()));

        runComposerProcess(command, taskDir, taskId, username);
        if (!outputFile.exists() || outputFile.length() <= 0) {
            throw new IllegalStateException("FFmpeg composer produced an empty output");
        }
        if (!resultFile.exists() || resultFile.length() <= 0) {
            throw new IllegalStateException("FFmpeg composer did not write a result file");
        }
        return parseComposeResult(resultFile);
    }

    private String buildComposeJobJson(List<ComposeInput> composeInputs, File taskDir, File outputFile) throws Exception {
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("output", outputFile.getAbsolutePath());
        job.put("tempDir", taskDir.getAbsolutePath());
        List<Map<String, Object>> segmentPayload = new ArrayList<>();
        for (ComposeInput input : composeInputs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("path", input.file.getAbsolutePath());
            item.put("shotNo", input.segment.shotNo);
            item.put("materialId", input.segment.material == null ? null : input.segment.material.getId());
            item.put("fileName", input.segment.material == null ? input.file.getName() : input.segment.material.getFileName());
            segmentPayload.add(item);
        }
        job.put("segments", segmentPayload);
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(job);
    }

    private File resolveComposerScript(File taskDir) throws Exception {
        if (!isBlank(composeScriptPath)) {
            File configuredScript = new File(composeScriptPath.trim());
            if (!configuredScript.exists() || !configuredScript.isFile()) {
                throw new IllegalStateException("video composer script is not found: " + composeScriptPath);
            }
            return configuredScript;
        }

        List<File> candidates = Arrays.asList(
                new File(System.getProperty("user.dir"), "atcdi-xcsc/src/main/resources/" + COMPOSER_SCRIPT_RESOURCE),
                new File(System.getProperty("user.dir"), "src/main/resources/" + COMPOSER_SCRIPT_RESOURCE),
                new File(System.getProperty("user.dir"), "../atcdi-xcsc/src/main/resources/" + COMPOSER_SCRIPT_RESOURCE)
        );
        for (File candidate : candidates) {
            if (candidate.exists() && candidate.isFile()) {
                return candidate.getCanonicalFile();
            }
        }

        ClassPathResource resource = new ClassPathResource(COMPOSER_SCRIPT_RESOURCE);
        if (!resource.exists()) {
            throw new IllegalStateException("video composer script resource is missing: " + COMPOSER_SCRIPT_RESOURCE);
        }
        File extractedScript = new File(taskDir, "video_compose_ffmpeg.py");
        try (InputStream inputStream = resource.getInputStream()) {
            Files.copy(inputStream, extractedScript.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return extractedScript;
    }

    private String resolveFfmpegBinary(boolean probe) {
        String configured = probe ? ffprobeBin : ffmpegBin;
        String name = probe ? "ffprobe" : "ffmpeg";
        if (isBlank(configured)) {
            throw new IllegalStateException("video-creation." + name + "-bin must be configured with the official FFmpeg executable path");
        }
        Path executablePath = Path.of(stripWrappingQuotes(configured.trim()));
        if (!Files.isRegularFile(executablePath)) {
            throw new IllegalStateException("configured " + name + " executable does not exist: " + executablePath);
        }
        return executablePath.toAbsolutePath().normalize().toString();
    }

    private int resolveComposeCrf() {
        int value = composeCrf == null ? DEFAULT_CRF : composeCrf;
        return Math.max(0, Math.min(51, value));
    }

    private String resolveComposePreset() {
        return firstNonBlank(composePreset, "slow");
    }

    private long resolveComposeTimeoutMinutes() {
        long value = composeTimeoutMinutes == null ? DEFAULT_FFMPEG_TIMEOUT_MINUTES : composeTimeoutMinutes;
        return Math.max(1L, value);
    }

    private void runComposerProcess(List<String> command, File workingDir, String taskId, String username) throws Exception {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(workingDir);
        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();
        List<String> outputTail = Collections.synchronizedList(new ArrayList<>());
        Thread outputThread = new Thread(() -> consumeComposerOutput(process, workingDir, taskId, username, outputTail),
                "video-compose-output-" + taskId);
        outputThread.setDaemon(true);
        outputThread.start();

        boolean finished = process.waitFor(resolveComposeTimeoutMinutes(), TimeUnit.MINUTES);
        if (!finished) {
            process.destroyForcibly();
            outputThread.join(5000);
            throw new IllegalStateException("FFmpeg composer timed out: " + trimProcessOutput(String.join("\n", outputTail)));
        }
        outputThread.join(5000);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("FFmpeg composer failed: " + trimProcessOutput(String.join("\n", outputTail)));
        }
    }

    private void consumeComposerOutput(Process process, File workingDir, String taskId, String username, List<String> outputTail) {
        Path logPath = new File(workingDir, "composer-process.log").toPath();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            String line;
            while ((line = reader.readLine()) != null) {
                writer.write(line);
                writer.newLine();
                rememberProcessLine(outputTail, line);
                handleComposerEvent(taskId, username, line);
            }
        } catch (Exception ignored) {
        }
    }

    private void rememberProcessLine(List<String> outputTail, String line) {
        synchronized (outputTail) {
            outputTail.add(line);
            if (outputTail.size() > 80) {
                outputTail.remove(0);
            }
        }
    }

    private void handleComposerEvent(String taskId, String username, String line) {
        if (isBlank(line) || !line.trim().startsWith("{")) {
            return;
        }
        try {
            Map<String, Object> payload = objectMapper.readValue(line, new TypeReference<Map<String, Object>>() {});
            Integer progress = parseProgress(payload.get("progress"));
            if (progress == null) {
                return;
            }
            String message = firstNonBlank(asText(payload.get("message")), asText(payload.get("event")));
            updateTask(taskId, TASK_RUNNING, Math.min(89, Math.max(26, progress)), message, null, null, null, username);
        } catch (Exception ignored) {
        }
    }

    private String asText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Integer parseProgress(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && !isBlank(text)) {
            try {
                return (int) Math.round(Double.parseDouble(text));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private ComposeProcessResult parseComposeResult(File resultFile) throws Exception {
        Map<String, Object> result = objectMapper.readValue(resultFile, new TypeReference<Map<String, Object>>() {});
        ComposeProcessResult processResult = new ComposeProcessResult();
        processResult.width = parseInt(result.get("width"), OUTPUT_WIDTH);
        processResult.height = parseInt(result.get("height"), OUTPUT_HEIGHT);
        processResult.frameRate = parseDouble(result.get("fps"), DEFAULT_OUTPUT_FRAME_RATE);
        processResult.duration = parseDouble(result.get("duration"), 0D);
        return processResult;
    }

    private int parseInt(Object value, int defaultValue) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && !isBlank(text)) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private double parseDouble(Object value, double defaultValue) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text && !isBlank(text)) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private String trimProcessOutput(String output) {
        if (output == null) {
            return "";
        }
        String clean = output.trim();
        return clean.length() <= 2000 ? clean : clean.substring(clean.length() - 2000);
    }

    private String stripWrappingQuotes(String value) {
        if (value == null || value.length() < 2) {
            return value;
        }
        if ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'"))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private ComposeUploadResult uploadComposeResult(File outputFile, String taskId) throws Exception {
        String bucket = firstNonBlank(videoCreationOutputBucket, minioConfig.getBucketName());
        if (isBlank(bucket)) {
            throw new IllegalStateException("MinIO video creation output bucket is not configured");
        }
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
        String objectName = "video-creation/" + taskId + ".mp4";
        try (FileInputStream inputStream = new FileInputStream(outputFile)) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .stream(inputStream, outputFile.length(), -1)
                    .contentType("video/mp4")
                    .build());
        }
        String baseUrl = firstNonBlank(minioConfig.getPublicUrl(), minioConfig.getUrl());
        return new ComposeUploadResult(bucket, objectName, stripTrailingSlash(baseUrl) + "/" + bucket + "/" + objectName);
    }

    private void updateTaskOutputLocation(String taskId, ComposeUploadResult uploadResult, String username) {
        VideoCreationTask entity = new VideoCreationTask();
        entity.setTaskId(taskId);
        entity.setOutputUrl(uploadResult.url);
        entity.setOutputBucket(uploadResult.bucket);
        entity.setOutputObject(uploadResult.objectName);
        entity.setUpdateBy(username);
        entity.setUpdateTime(new Date());
        videoCreationTaskMapper.updateVideoCreationTask(entity);
    }

    private Long registerComposeResult(String taskId, ComposeUploadResult uploadResult, File outputFile, List<ComposeSegment> segments,
                                       String title, String username, String outputFolderId, VideoOutputProfile outputProfile) {
        if (CollectionUtils.isEmpty(segments)) {
            return null;
        }
        Date now = new Date();
        VideoCreationResult result = new VideoCreationResult();
        result.setTaskId(taskId);
        result.setTitle(title);
        result.setFileName(title + ".mp4");
        result.setBucket(uploadResult.bucket);
        result.setObjectName(uploadResult.objectName);
        result.setUrl(uploadResult.url);
        result.setFileSize(outputFile.length());
        result.setExtension("mp4");
        result.setResolution(outputProfile.width + "x" + outputProfile.height);
        result.setDuration(outputProfile.durationSeconds > 0 ? outputProfile.durationSeconds : null);
        result.setOutputFolderId(outputFolderId);
        result.setSourceMaterialIds(buildSourceMaterialIds(segments));
        result.setSourceSegmentsJson(buildSourceSegmentsJson(segments));
        result.setCreateBy(username);
        result.setCreateTime(now);
        result.setUpdateBy(username);
        result.setUpdateTime(now);
        videoCreationResultMapper.insertVideoCreationResult(result);
        return result.getId();
    }

    private String buildSourceMaterialIds(List<ComposeSegment> segments) {
        if (CollectionUtils.isEmpty(segments)) {
            return "";
        }
        return segments.stream()
                .filter(segment -> segment != null && segment.material != null)
                .map(segment -> String.valueOf(segment.material.getId()))
                .collect(Collectors.joining(","));
    }

    private String buildSourceSegmentsJson(List<ComposeSegment> segments) {
        if (CollectionUtils.isEmpty(segments)) {
            return "[]";
        }
        List<Map<String, Object>> sourceSegments = new ArrayList<>();
        for (ComposeSegment segment : segments) {
            if (segment == null || segment.material == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("shotNo", segment.shotNo);
            item.put("materialId", segment.material.getId());
            item.put("fileName", segment.material.getFileName());
            item.put("minioPath", segment.material.getMinioPath());
            sourceSegments.add(item);
        }
        return toJson(sourceSegments);
    }

    private String resolveOutputFolderId(VideoComposeRequest request, List<ComposeSegment> segments) {
        String outputFolderId = request == null ? null : request.getOutputFolderId();
        String resolvedFolderId = resolveFolderIdentifierToBizId(outputFolderId);
        if (!isBlank(resolvedFolderId)) {
            return resolvedFolderId;
        }
        if (CollectionUtils.isEmpty(segments) || segments.get(0).material == null) {
            throw new IllegalArgumentException("合成结果所属目录不能为空");
        }
        resolvedFolderId = resolveFolderIdentifierToBizId(segments.get(0).material.getFolderId());
        if (isBlank(resolvedFolderId)) {
            throw new IllegalArgumentException("合成结果所属目录无效：" + segments.get(0).material.getFolderId());
        }
        return resolvedFolderId;
    }

    private String resolveFolderIdentifierToBizId(String folderIdentifier) {
        if (isBlank(folderIdentifier)) {
            return null;
        }
        String cleanFolderIdentifier = folderIdentifier.trim();
        FolderPath folderPath = folderPathMapper.selectFolderPathByBizId(cleanFolderIdentifier);
        if (folderPath != null && !isBlank(folderPath.getBizId())) {
            return folderPath.getBizId();
        }
        try {
            folderPath = folderPathMapper.selectFolderPathById(Long.parseLong(cleanFolderIdentifier));
            if (folderPath != null && !isBlank(folderPath.getBizId())) {
                return folderPath.getBizId();
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
        return null;
    }

    private MinioObjectRef parseMinioObject(String path) {
        if (isBlank(path)) {
            throw new IllegalArgumentException("素材缺少MinIO路径");
        }
        String bucket = minioConfig.getBucketName();
        String objectName = path.trim();
        if (objectName.startsWith("http://") || objectName.startsWith("https://")) {
            String uriPath = extractUrlPath(objectName);
            MinioObjectRef objectRef = parseMinioPath(uriPath, bucket, path);
            bucket = objectRef.bucket;
            objectName = objectRef.objectName;
        } else {
            MinioObjectRef objectRef = parseMinioPath(objectName, bucket, path);
            bucket = objectRef.bucket;
            objectName = objectRef.objectName;
        }
        objectName = URLDecoder.decode(objectName, StandardCharsets.UTF_8);
        if (isBlank(bucket) || isBlank(objectName)) {
            throw new IllegalArgumentException("MinIO路径格式错误：" + path);
        }
        return new MinioObjectRef(bucket, objectName);
    }

    private String extractUrlPath(String url) {
        String cleanUrl = stripQueryAndFragment(url);
        int schemeIndex = cleanUrl.indexOf("://");
        if (schemeIndex < 0) {
            return cleanUrl;
        }
        int pathIndex = cleanUrl.indexOf('/', schemeIndex + 3);
        return pathIndex < 0 ? "" : cleanUrl.substring(pathIndex + 1);
    }

    private MinioObjectRef parseMinioPath(String path, String configuredBucket, String originalPath) {
        String cleanPath = trimLeadingSlash(stripQueryAndFragment(path));
        if (isBlank(cleanPath)) {
            throw new IllegalArgumentException("MinIO路径格式错误：" + originalPath);
        }

        String bucket = configuredBucket;
        String objectName = cleanPath;
        if (!isBlank(bucket)) {
            String bucketPrefix = bucket + "/";
            int bucketIndex = cleanPath.indexOf("/" + bucketPrefix);
            if (cleanPath.startsWith(bucketPrefix)) {
                objectName = cleanPath.substring(bucketPrefix.length());
            } else if (bucketIndex >= 0) {
                objectName = cleanPath.substring(bucketIndex + bucketPrefix.length() + 1);
            }
        } else {
            int slashIndex = cleanPath.indexOf('/');
            if (slashIndex < 0) {
                throw new IllegalArgumentException("MinIO路径格式错误：" + originalPath);
            }
            bucket = cleanPath.substring(0, slashIndex);
            objectName = cleanPath.substring(slashIndex + 1);
        }
        return new MinioObjectRef(bucket, objectName);
    }

    private String stripQueryAndFragment(String value) {
        if (value == null) {
            return "";
        }
        int queryIndex = value.indexOf('?');
        int fragmentIndex = value.indexOf('#');
        int endIndex = value.length();
        if (queryIndex >= 0) {
            endIndex = Math.min(endIndex, queryIndex);
        }
        if (fragmentIndex >= 0) {
            endIndex = Math.min(endIndex, fragmentIndex);
        }
        return value.substring(0, endIndex);
    }

    private String outputResolution() {
        return OUTPUT_WIDTH + "x" + OUTPUT_HEIGHT;
    }

    private void cleanupTaskDir(File taskDir) {
        if (taskDir == null || !taskDir.exists()) {
            return;
        }
        try {
            Files.walk(taskDir.toPath())
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (Exception ignored) {
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    private String trimLeadingSlash(String text) {
        String result = text == null ? "" : text;
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        return result;
    }

    private String stripTrailingSlash(String text) {
        if (isBlank(text)) {
            return "";
        }
        String result = text.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private List<VideoShotDto> requestStoryboardFromModel(VideoStoryboardRequest request) {
        if (isBlank(splitStoryboardUrl)) {
            throw new IllegalStateException("未配置分镜拆分模型地址 ai.url_split_storyboard");
        }
        int targetShotCount = clamp(request.getTargetShotCount(), 1, 1, MAX_SHOT_COUNT);
        Map<String, Object> payload = new HashMap<>();
        payload.put("text", request.getScript());
        payload.put("storyboard_count", targetShotCount);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Object response;
        try {
            response = restTemplate.postForObject(splitStoryboardUrl, new HttpEntity<>(payload, headers), Object.class);
        } catch (Exception e) {
            throw new IllegalStateException("调用分镜拆分模型失败：" + firstNonBlank(e.getMessage(), e.getClass().getSimpleName()), e);
        }

        List<VideoShotDto> parts = parseSplitStoryboardResponse(response);
        if (CollectionUtils.isEmpty(parts)) {
            throw new IllegalStateException("分镜拆分模型未返回有效分镜");
        }
        if (parts.size() != targetShotCount) {
            throw new IllegalStateException("分镜拆分模型返回数量不符合要求，期望 "
                    + targetShotCount + " 个，实际 " + parts.size() + " 个");
        }

        return parts;
    }

    private List<VideoShotDto> parseSplitStoryboardResponse(Object response) {
        Object partsObj = unwrapModelData(response);
        if (partsObj instanceof Map<?, ?> map) {
            Object parts = map.get("parts");
            if (parts == null) {
                parts = map.get("storyboards");
            }
            partsObj = parts == null ? partsObj : parts;
        }
        if (partsObj instanceof String text) {
            try {
                Object parsed = objectMapper.readValue(text, Object.class);
                return parseSplitStoryboardResponse(parsed);
            } catch (Exception ignored) {
                return Collections.emptyList();
            }
        }
        if (!(partsObj instanceof List<?> parts)) {
            return Collections.emptyList();
        }

        List<VideoShotDto> shots = new ArrayList<>();
        for (Object item : parts) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            String content = cleanText(firstNonBlank(asText(map.get("content")), asText(map.get("text"))));
            if (isBlank(content)) {
                continue;
            }
            VideoShotDto shot = new VideoShotDto();
            shot.setShotNo(parseInt(firstNonBlank(asText(map.get("part_id")), asText(map.get("shotNo"))), shots.size() + 1));
            shot.setText(content);
            shot.setVisualDescription(cleanText(asText(map.get("visualDescription"))));
            shots.add(shot);
            if (shots.size() >= MAX_SHOT_COUNT) {
                break;
            }
        }
        return shots;
    }

    private List<String> requestTagsFromModel(String text) {
        if (isBlank(extractTagsUrl) || isBlank(text)) {
            throw new IllegalStateException("未配置检索标签提取模型地址 ai.url_extract_tags");
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("text", text);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Object response;
        try {
            response = restTemplate.postForObject(extractTagsUrl, new HttpEntity<>(payload, headers), Object.class);
        } catch (Exception e) {
            throw new IllegalStateException("调用检索标签提取模型失败：" + firstNonBlank(e.getMessage(), e.getClass().getSimpleName()), e);
        }

        List<String> tags = parseTagResponse(response);
        if (CollectionUtils.isEmpty(tags)) {
            throw new IllegalStateException("检索标签提取模型未返回有效标签");
        }
        return tags;
    }

    private List<String> parseTagResponse(Object response) {
        Object tagsObj = unwrapModelData(response);
        if (tagsObj instanceof Map<?, ?> map) {
            tagsObj = map.get("tags");
        }
        if (tagsObj instanceof String text) {
            try {
                Object parsed = objectMapper.readValue(text, Object.class);
                return parseTagResponse(parsed);
            } catch (Exception ignored) {
                return Collections.emptyList();
            }
        }
        if (!(tagsObj instanceof List<?> tags)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        for (Object tag : tags) {
            result.add(asText(tag));
        }
        return cleanTags(result);
    }

    private Object unwrapModelData(Object response) {
        if (response instanceof Map<?, ?> map) {
            Object success = map.get("success");
            if (success instanceof Boolean bool && !bool) {
                throw new IllegalStateException(firstNonBlank(asText(map.get("error")), "AI model request failed"));
            }
            if (map.containsKey("data")) {
                return map.get("data");
            }
        }
        return response;
    }

    private List<VideoShotDto> normalizeShots(List<VideoShotDto> shots) {
        List<VideoShotDto> result = new ArrayList<>();
        int index = 1;
        for (VideoShotDto shot : shots) {
            if (shot == null) {
                continue;
            }
            String text = cleanText(shot.getText());
            String visualDescription = cleanText(shot.getVisualDescription());
            if (isBlank(text)) {
                continue;
            }
            VideoShotDto normalized = new VideoShotDto();
            normalized.setShotNo(index++);
            normalized.setText(text);
            normalized.setVisualDescription(visualDescription);
            normalized.setTags(Collections.emptyList());
            result.add(normalized);
            if (result.size() >= MAX_SHOT_COUNT) {
                break;
            }
        }
        return result;
    }

    private List<VideoShotMaterialDto> resolveVideoCandidatesByTags(String query, int topK, VideoShotDto shot) {
        String keyWords = cleanMaterialTagKeywords(query);
        if (isBlank(keyWords)) {
            return Collections.emptyList();
        }

        FilePathMapping condition = new FilePathMapping();
        condition.setKeyWords(keyWords);
        condition.setFileTypeList(new ArrayList<>(VIDEO_TYPES));
        condition.setCreateStartTime(cleanText(shot == null ? null : shot.getCreateStartTime()));
        condition.setCreateEndTime(cleanText(shot == null ? null : shot.getCreateEndTime()));
        List<String> folderIds = resolveRecursiveFolderBizIds(shot == null ? null : shot.getFolderId());
        if (CollectionUtils.isEmpty(folderIds)) {
            return Collections.emptyList();
        }
        condition.setFolderIds(folderIds);
        List<FilePathMapping> materials = filePathMappingService.selectFilePathMappingList(condition);
        if (CollectionUtils.isEmpty(materials)) {
            return Collections.emptyList();
        }

        Map<Long, FilePathMapping> uniqueVideoMap = new LinkedHashMap<>();
        for (FilePathMapping material : materials) {
            if (material != null && material.getId() > 0 && isVideo(material)) {
                uniqueVideoMap.putIfAbsent(material.getId(), material);
            }
            if (uniqueVideoMap.size() >= topK) {
                break;
            }
        }

        List<VideoShotMaterialDto> candidates = new ArrayList<>();
        for (FilePathMapping material : uniqueVideoMap.values()) {
            candidates.add(toMaterialDto(material));
            if (candidates.size() >= topK) {
                break;
            }
        }
        return candidates;
    }

    private List<VideoShotMaterialDto> resolveVideoCandidatesByMilvus(String query, int topK, VideoShotDto shot) {
        String searchQuery = cleanMaterialTagKeywords(query);
        if (isBlank(searchQuery)) {
            return Collections.emptyList();
        }

        List<String> folderIds = resolveRecursiveFolderBizIds(shot == null ? null : shot.getFolderId());
        if (CollectionUtils.isEmpty(folderIds)) {
            return Collections.emptyList();
        }

        List<Long> fileIds;
        try {
            fileIds = annotationFileComponent.requestAiSearchIds(searchQuery, null);
        } catch (Exception e) {
            throw new IllegalStateException("调用素材AI检索服务失败：" + firstNonBlank(e.getMessage(), e.getClass().getSimpleName()), e);
        }
        if (CollectionUtils.isEmpty(fileIds)) {
            return Collections.emptyList();
        }

        FilePathMapping condition = new FilePathMapping();
        condition.setFolderIds(folderIds);
        condition.setFileTypeList(new ArrayList<>(VIDEO_TYPES));
        condition.setCreateStartTime(cleanText(shot == null ? null : shot.getCreateStartTime()));
        condition.setCreateEndTime(cleanText(shot == null ? null : shot.getCreateEndTime()));

        List<FilePathMapping> materials = filePathMappingService.selectFileListByFileIds(condition, fileIds);
        if (CollectionUtils.isEmpty(materials)) {
            return Collections.emptyList();
        }

        Map<Long, FilePathMapping> materialMap = new LinkedHashMap<>();
        for (FilePathMapping material : materials) {
            if (material != null && material.getId() > 0 && isVideo(material)) {
                materialMap.putIfAbsent(material.getId(), material);
            }
        }

        List<VideoShotMaterialDto> candidates = new ArrayList<>();
        for (Long fileId : fileIds) {
            FilePathMapping material = materialMap.get(fileId);
            if (material == null) {
                continue;
            }
            candidates.add(toMaterialDto(material));
            if (candidates.size() >= topK) {
                break;
            }
        }
        return candidates;
    }

    private boolean isVideo(FilePathMapping material) {
        if (material == null) {
            return false;
        }
        String path = firstNonBlank(material.getMinioPath(), material.getLocalPath(), material.getFileName());
        String ext = extension(path);
        if (!isBlank(ext)) {
            return VIDEO_TYPES.contains(ext);
        }
        String type = material.getFileType();
        if (!isBlank(type) && ("视频".equals(type.trim()) || type.toLowerCase(Locale.ROOT).contains("video")
                || VIDEO_TYPES.contains(type.toLowerCase(Locale.ROOT)))) {
            return true;
        }
        return false;
    }

    private VideoShotMaterialDto toMaterialDto(FilePathMapping material) {
        VideoShotMaterialDto dto = new VideoShotMaterialDto();
        dto.setId(material.getId());
        dto.setFileName(material.getFileName());
        dto.setMinioPath(material.getMinioPath());
        dto.setCoverPath(material.getCoverPath());
        dto.setFileType(material.getFileType());
        dto.setFileResolution(material.getFileResolution());
        dto.setFileSize(material.getFileSize());
        dto.setScore(null);
        return dto;
    }

    private VideoShotDto copyShot(VideoShotDto shot) {
        VideoShotDto copy = new VideoShotDto();
        copy.setShotNo(shot.getShotNo());
        copy.setText(shot.getText());
        copy.setVisualDescription(shot.getVisualDescription());
        copy.setTags(cleanSearchTags(shot.getTags()));
        copy.setFolderId(shot.getFolderId());
        copy.setCreateStartTime(shot.getCreateStartTime());
        copy.setCreateEndTime(shot.getCreateEndTime());
        copy.setSelectedMaterialId(shot.getSelectedMaterialId());
        return copy;
    }

    private List<String> resolveRecursiveFolderBizIds(String folderId) {
        if (isBlank(folderId)) {
            return Collections.emptyList();
        }
        String rootBizId = resolveFolderIdentifierToBizId(folderId);
        if (isBlank(rootBizId)) {
            return Collections.emptyList();
        }
        if (!folderPathService.hasFolderAccess(rootBizId, SecurityUtils.getLoginUser().getUser())) {
            return Collections.emptyList();
        }

        LinkedHashSet<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootBizId);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (isBlank(current) || !result.add(current)) {
                continue;
            }
            List<FolderPath> children = folderPathMapper.selectChildFoldersByPid(current);
            if (CollectionUtils.isEmpty(children)) {
                continue;
            }
            for (FolderPath child : children) {
                if (child != null && !isBlank(child.getBizId())) {
                    queue.add(child.getBizId());
                }
            }
        }
        return new ArrayList<>(result);
    }

    private List<String> cleanTags(List<String> tags) {
        return cleanTags(tags, 10);
    }

    private List<String> cleanSearchTags(List<String> tags) {
        return cleanTags(tags, 0);
    }

    private List<String> cleanTags(List<String> tags, int maxCount) {
        if (CollectionUtils.isEmpty(tags)) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String tag : tags) {
            String clean = cleanText(tag);
            if (!isBlank(clean)) {
                result.add(clean);
            }
            if (maxCount > 0 && result.size() >= maxCount) {
                break;
            }
        }
        return new ArrayList<>(result);
    }

    private String joinTags(List<String> tags) {
        if (CollectionUtils.isEmpty(tags)) {
            return "";
        }
        return tags.stream()
                .map(this::cleanText)
                .filter(tag -> !isBlank(tag))
                .collect(Collectors.joining(" "));
    }

    private String resolveAssetSearchMode(String searchMode) {
        if (isBlank(searchMode)) {
            return SEARCH_MODE_KEYWORD;
        }
        String normalized = searchMode.trim().toLowerCase(Locale.ROOT);
        if (SEARCH_MODE_MILVUS.equals(normalized) || "vector".equals(normalized) || "ai".equals(normalized)) {
            return SEARCH_MODE_MILVUS;
        }
        return SEARCH_MODE_KEYWORD;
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

    private String cleanMaterialTagKeywords(String text) {
        return cleanText(text)
                .replaceAll("\\s+", " ")
                .trim();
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

    private static class VideoOutputProfile {
        private final int width;
        private final int height;
        private final double frameRate;
        private final long durationSeconds;

        private VideoOutputProfile(int width, int height, double frameRate, long durationSeconds) {
            this.width = width;
            this.height = height;
            this.frameRate = frameRate;
            this.durationSeconds = durationSeconds;
        }
    }

    private static class ComposeSegment {
        private Integer shotNo;
        private FilePathMapping material;
    }

    private static class ComposeInput {
        private final ComposeSegment segment;
        private final File file;

        private ComposeInput(ComposeSegment segment, File file) {
            this.segment = segment;
            this.file = file;
        }
    }

    private static class ComposeProcessResult {
        private int width = OUTPUT_WIDTH;
        private int height = OUTPUT_HEIGHT;
        private double frameRate = DEFAULT_OUTPUT_FRAME_RATE;
        private double duration;
    }

    private static class MinioObjectRef {
        private final String bucket;
        private final String objectName;

        private MinioObjectRef(String bucket, String objectName) {
            this.bucket = bucket;
            this.objectName = objectName;
        }
    }

    private static class ComposeUploadResult {
        private final String bucket;
        private final String objectName;
        private final String url;

        private ComposeUploadResult(String bucket, String objectName, String url) {
            this.bucket = bucket;
            this.objectName = objectName;
            this.url = url;
        }
    }
}
