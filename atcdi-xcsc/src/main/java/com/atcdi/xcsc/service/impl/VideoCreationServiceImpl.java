package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoComposeRequest;
import com.atcdi.xcsc.domain.video.VideoComposeShotRequest;
import com.atcdi.xcsc.domain.video.VideoComposeTaskDto;
import com.atcdi.xcsc.domain.video.VideoCreationTask;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoShotMaterialDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.mapper.VideoCreationTaskMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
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
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameFilter;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collections;
import java.util.Date;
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
import java.util.stream.Collectors;

@Service
public class VideoCreationServiceImpl implements IVideoCreationService {
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int DEFAULT_SHOT_DURATION = 5;
    private static final int MAX_SHOT_COUNT = 20;
    private static final int OUTPUT_FRAME_RATE = 30;
    private static final String TASK_PENDING = "PENDING";
    private static final String TASK_RUNNING = "RUNNING";
    private static final String TASK_SUCCESS = "SUCCESS";
    private static final String TASK_FAILED = "FAILED";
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

    @Autowired
    private MinioClient minioClient;

    @Autowired
    private MinioConfig minioConfig;

    @Autowired
    private VideoCreationTaskMapper videoCreationTaskMapper;

    @Autowired
    private FilePathMappingMapper filePathMappingMapper;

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

    @Override
    public VideoComposeTaskDto composeVideo(VideoComposeRequest request) {
        List<ComposeSegment> segments = resolveComposeSegments(request);
        String taskId = UUID.randomUUID().toString().replace("-", "");
        String username = currentUsername();
        String title = normalizeTitle(request == null ? null : request.getTitle());
        String resolution = request == null ? null : request.getResolution();
        VideoComposeTaskDto task = newTask(taskId, title);
        composeTasks.put(taskId, task);
        videoCreationTaskMapper.insertVideoCreationTask(toTaskEntity(task, request, segments.size(), resolution, username));

        composeExecutor.submit(() -> runComposeTask(taskId, segments, request, resolution, title, username));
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
        List<FilePathMapping> visibleFiles = filePathMappingService.selectFileListByFileIds(new FilePathMapping(), materialIds);
        Map<Long, FilePathMapping> fileMap = new LinkedHashMap<>();
        for (FilePathMapping file : visibleFiles) {
            if (file != null) {
                fileMap.put(file.getId(), file);
            }
        }

        List<ComposeSegment> segments = new ArrayList<>();
        for (VideoComposeShotRequest shot : validShots) {
            FilePathMapping file = fileMap.get(shot.getMaterialId());
            if (file == null) {
                throw new IllegalArgumentException("素材不存在或当前用户无权访问：" + shot.getMaterialId());
            }
            if (!isVideo(file)) {
                throw new IllegalArgumentException("所选素材不是视频文件：" + shot.getMaterialId());
            }
            ComposeSegment segment = new ComposeSegment();
            segment.shotNo = shot.getShotNo();
            segment.duration = clamp(shot.getDuration(), DEFAULT_SHOT_DURATION, 1, 120);
            segment.file = file;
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
        entity.setResolution(firstNonBlank(resolution, "720p"));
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

    private void runComposeTask(String taskId, List<ComposeSegment> segments, VideoComposeRequest request,
                                String resolution, String title, String username) {
        File taskDir = null;
        try {
            updateTask(taskId, TASK_RUNNING, 5, "preparing materials", null, null, null, username);
            taskDir = createTaskDir(taskId);
            List<File> inputFiles = new ArrayList<>();
            for (int i = 0; i < segments.size(); i++) {
                inputFiles.add(downloadMaterial(segments.get(i).file, taskDir));
                int progress = 5 + Math.round((i + 1) * 20F / segments.size());
                updateTask(taskId, TASK_RUNNING, progress, "downloading materials", null, null, null, username);
            }

            File outputFile = new File(taskDir, "output.mp4");
            int[] outputSize = parseResolution(resolution);
            updateTask(taskId, TASK_RUNNING, 30, "composing video", null, null, null, username);
            composeVideoFiles(inputFiles, segments, outputFile, outputSize[0], outputSize[1], taskId, username);

            updateTask(taskId, TASK_RUNNING, 90, "uploading result", null, null, null, username);
            ComposeUploadResult uploadResult = uploadComposeResult(outputFile, taskId);
            updateTaskOutputLocation(taskId, uploadResult, username);
            Long materialId = registerComposeResult(uploadResult, outputFile, segments, request, title, username, outputSize);
            updateTask(taskId, TASK_SUCCESS, 100, "completed", uploadResult.url, null, materialId, username);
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
            task.setProgress(progress);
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

    private File downloadMaterial(FilePathMapping file, File taskDir) throws Exception {
        MinioObjectRef objectRef = parseMinioObject(firstNonBlank(file.getMinioPath(), file.getLocalPath()));
        String ext = extension(objectRef.objectName);
        if (isBlank(ext)) {
            ext = "mp4";
        }
        File target = new File(taskDir, "input-" + file.getId() + "." + ext);
        try (InputStream inputStream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(objectRef.bucket)
                .object(objectRef.objectName)
                .build())) {
            Files.copy(inputStream, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    private void composeVideoFiles(List<File> inputFiles, List<ComposeSegment> segments, File outputFile,
                                   int outputWidth, int outputHeight, String taskId, String username) throws Exception {
        FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(outputFile, outputWidth, outputHeight, 0);
        recorder.setFormat("mp4");
        recorder.setVideoCodec(avcodec.AV_CODEC_ID_H264);
        recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
        recorder.setFrameRate(OUTPUT_FRAME_RATE);
        recorder.setVideoBitrate(3_000_000);
        recorder.setVideoOption("preset", "veryfast");
        recorder.setVideoOption("crf", "23");

        long totalFrames = 0;
        recorder.start();
        try {
            for (int i = 0; i < inputFiles.size(); i++) {
                int progressStart = 30 + Math.round(i * 55F / inputFiles.size());
                updateTask(taskId, TASK_RUNNING, progressStart, "processing shot " + (i + 1), null, null, null, username);
                totalFrames = appendVideoSegment(recorder, inputFiles.get(i), segments.get(i).duration,
                        outputWidth, outputHeight, totalFrames);
                int progressEnd = 30 + Math.round((i + 1) * 55F / inputFiles.size());
                updateTask(taskId, TASK_RUNNING, progressEnd, "composing video", null, null, null, username);
            }
            if (totalFrames <= 0) {
                throw new IllegalStateException("未读取到可用的视频画面");
            }
        } finally {
            recorder.stop();
            recorder.release();
        }
    }

    private long appendVideoSegment(FFmpegFrameRecorder recorder, File inputFile, int duration,
                                    int outputWidth, int outputHeight, long totalFrames) throws Exception {
        FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(inputFile);
        grabber.start();
        FFmpegFrameFilter filter = null;
        try {
            int inputWidth = Math.max(1, grabber.getImageWidth());
            int inputHeight = Math.max(1, grabber.getImageHeight());
            filter = new FFmpegFrameFilter(buildScaleFilter(outputWidth, outputHeight), inputWidth, inputHeight);
            filter.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
            filter.start();

            long maxFrames = (long) duration * OUTPUT_FRAME_RATE;
            long segmentFrames = 0;
            Frame frame;
            while ((frame = grabber.grabImage()) != null && segmentFrames < maxFrames) {
                filter.push(frame);
                Frame scaledFrame;
                while ((scaledFrame = filter.pullImage()) != null && segmentFrames < maxFrames) {
                    scaledFrame.timestamp = Math.round(totalFrames * 1_000_000D / OUTPUT_FRAME_RATE);
                    recorder.record(scaledFrame);
                    totalFrames++;
                    segmentFrames++;
                }
            }
            return totalFrames;
        } finally {
            if (filter != null) {
                filter.stop();
                filter.release();
            }
            grabber.stop();
            grabber.release();
        }
    }

    private String buildScaleFilter(int outputWidth, int outputHeight) {
        return "scale=" + outputWidth + ":" + outputHeight + ":force_original_aspect_ratio=decrease,"
                + "pad=" + outputWidth + ":" + outputHeight + ":(ow-iw)/2:(oh-ih)/2,setsar=1";
    }

    private ComposeUploadResult uploadComposeResult(File outputFile, String taskId) throws Exception {
        String bucket = minioConfig.getBucketName();
        if (isBlank(bucket)) {
            throw new IllegalStateException("MinIO bucketName未配置");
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

    private Long registerComposeResult(ComposeUploadResult uploadResult, File outputFile, List<ComposeSegment> segments,
                                       VideoComposeRequest request, String title, String username, int[] outputSize) {
        if (CollectionUtils.isEmpty(segments)) {
            return null;
        }
        String outputFolderId = request == null ? null : request.getOutputFolderId();
        if (isBlank(outputFolderId)) {
            outputFolderId = segments.get(0).file.getFolderId();
        }
        if (isBlank(outputFolderId)) {
            return null;
        }

        Date now = new Date();
        FilePathMapping mapping = new FilePathMapping();
        mapping.setFolderId(outputFolderId);
        mapping.setMinioPath(uploadResult.url);
        mapping.setLocalPath(uploadResult.objectName);
        mapping.setFileName(title + ".mp4");
        mapping.setFileType("mp4");
        mapping.setFileResolution(outputSize[0] + "x" + outputSize[1]);
        mapping.setFileSize(String.format(Locale.ROOT, "%.2f", outputFile.length() / 1024D / 1024D));
        mapping.setAnnotationStatus("0");
        mapping.setMilvusStatus(0);
        mapping.setCreateBy(username);
        mapping.setCreateTime(now);
        mapping.setUpdateBy(username);
        mapping.setUpdateTime(now);
        filePathMappingMapper.insertFilePathMapping(mapping);
        return mapping.getId();
    }

    private MinioObjectRef parseMinioObject(String path) {
        if (isBlank(path)) {
            throw new IllegalArgumentException("素材缺少MinIO路径");
        }
        String bucket = minioConfig.getBucketName();
        String objectName = path.trim();
        if (objectName.startsWith("http://") || objectName.startsWith("https://")) {
            URI uri = URI.create(objectName);
            String uriPath = trimLeadingSlash(uri.getPath());
            int slashIndex = uriPath.indexOf('/');
            if (slashIndex < 0) {
                throw new IllegalArgumentException("MinIO路径格式错误：" + path);
            }
            bucket = uriPath.substring(0, slashIndex);
            objectName = uriPath.substring(slashIndex + 1);
        } else {
            objectName = trimLeadingSlash(objectName);
            if (!isBlank(bucket) && objectName.startsWith(bucket + "/")) {
                objectName = objectName.substring(bucket.length() + 1);
            }
        }
        objectName = URLDecoder.decode(objectName, StandardCharsets.UTF_8);
        if (isBlank(bucket) || isBlank(objectName)) {
            throw new IllegalArgumentException("MinIO路径格式错误：" + path);
        }
        return new MinioObjectRef(bucket, objectName);
    }

    private int[] parseResolution(String resolution) {
        String value = isBlank(resolution) ? "720p" : resolution.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "1080p", "1920x1080" -> new int[]{1920, 1080};
            case "2k", "1440p", "2560x1440" -> new int[]{2560, 1440};
            case "480p", "854x480" -> new int[]{854, 480};
            default -> new int[]{1280, 720};
        };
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

    private static class ComposeSegment {
        private Integer shotNo;
        private Integer duration;
        private FilePathMapping file;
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
