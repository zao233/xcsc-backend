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
import com.atcdi.xcsc.service.IVideoCreationService;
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
import org.bytedeco.javacpp.Loader;
import org.bytedeco.javacv.FFmpegFrameGrabber;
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
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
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
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class VideoCreationServiceImpl implements IVideoCreationService {
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final int DEFAULT_SHOT_DURATION = 5;
    private static final int MAX_SHOT_COUNT = 20;
    private static final double DEFAULT_OUTPUT_FRAME_RATE = 30D;
    private static final long FFMPEG_TIMEOUT_MINUTES = 60L;
    private static final String TASK_PENDING = "PENDING";
    private static final String TASK_RUNNING = "RUNNING";
    private static final String TASK_SUCCESS = "SUCCESS";
    private static final String TASK_FAILED = "FAILED";
    private static final Set<String> VIDEO_TYPES = new LinkedHashSet<>(Arrays.asList(
            "mp4", "mov", "avi", "mkv", "flv", "wmv", "webm", "m4v", "mpeg", "mpg"
    ));

    @Value("${ai.url_storyboard:}")
    private String storyboardUrl;

    @Value("${video-creation.output-bucket:}")
    private String videoCreationOutputBucket;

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
    private IFilePathMappingService filePathMappingService;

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

            List<VideoShotMaterialDto> candidates = resolveVideoCandidatesByTags(query, topK);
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
        String resolution = request == null ? null : request.getResolution();
        VideoComposeTaskDto task = newTask(taskId, title);
        composeTasks.put(taskId, task);
        videoCreationTaskMapper.insertVideoCreationTask(toTaskEntity(task, request, segments.size(), resolution, username));

        composeExecutor.submit(() -> runComposeTask(taskId, segments, resolution, title, username, outputFolderId));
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
            segment.duration = clamp(shot.getDuration(), DEFAULT_SHOT_DURATION, 1, 120);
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
                                String resolution, String title, String username, String outputFolderId) {
        File taskDir = null;
        try {
            updateTask(taskId, TASK_RUNNING, 5, "preparing materials", null, null, null, username);
            taskDir = createTaskDir(taskId);
            List<File> inputFiles = new ArrayList<>();
            for (int i = 0; i < segments.size(); i++) {
                inputFiles.add(downloadMaterial(segments.get(i).material, taskDir));
                int progress = 5 + Math.round((i + 1) * 20F / segments.size());
                updateTask(taskId, TASK_RUNNING, progress, "downloading materials", null, null, null, username);
            }

            File outputFile = new File(taskDir, "output.mp4");
            VideoOutputProfile outputProfile = resolveOutputProfile(inputFiles, resolution);
            updateTask(taskId, TASK_RUNNING, 30, "composing video without transcoding", null, null, null, username);
            composeVideoFiles(inputFiles, segments, outputFile);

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

    private VideoOutputProfile resolveOutputProfile(List<File> inputFiles, String resolution) throws Exception {
        if (CollectionUtils.isEmpty(inputFiles)) {
            throw new IllegalArgumentException("no input videos");
        }
        VideoOutputProfile sourceProfile = probeVideoProfile(inputFiles.get(0));
        if (isOriginalResolution(resolution)) {
            return sourceProfile;
        }
        int[] requestedSize = parseResolution(resolution);
        return new VideoOutputProfile(requestedSize[0], requestedSize[1], sourceProfile.frameRate);
    }

    private VideoOutputProfile probeVideoProfile(File inputFile) throws Exception {
        FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(inputFile);
        grabber.start();
        try {
            int width = Math.max(1, grabber.getImageWidth());
            int height = Math.max(1, grabber.getImageHeight());
            double frameRate = normalizeFrameRate(grabber.getVideoFrameRate());
            return new VideoOutputProfile(width, height, frameRate);
        } finally {
            grabber.stop();
            grabber.release();
        }
    }

    private void composeVideoFiles(List<File> inputFiles, List<ComposeSegment> segments, File outputFile) throws Exception {
        File concatFile = new File(outputFile.getParentFile(), "concat-list.txt");
        Files.writeString(concatFile.toPath(), buildConcatList(inputFiles, segments), StandardCharsets.UTF_8);
        List<String> command = new ArrayList<>();
        command.add(Loader.load(org.bytedeco.ffmpeg.ffmpeg.class));
        command.add("-y");
        command.add("-hide_banner");
        command.add("-f");
        command.add("concat");
        command.add("-safe");
        command.add("0");
        command.add("-i");
        command.add(concatFile.getAbsolutePath());
        command.add("-map");
        command.add("0:v:0");
        command.add("-c:v");
        command.add("copy");
        command.add("-an");
        command.add("-fflags");
        command.add("+genpts");
        command.add("-avoid_negative_ts");
        command.add("make_zero");
        command.add("-movflags");
        command.add("+faststart");
        command.add(outputFile.getAbsolutePath());
        runFfmpegCommand(command, outputFile.getParentFile());
        if (!outputFile.exists() || outputFile.length() <= 0) {
            throw new IllegalStateException("FFmpeg stream copy compose produced an empty output");
        }
    }

    private String buildConcatList(List<File> inputFiles, List<ComposeSegment> segments) {
        StringBuilder builder = new StringBuilder("ffconcat version 1.0\n");
        for (int i = 0; i < inputFiles.size(); i++) {
            builder.append("file '").append(toFfmpegConcatPath(inputFiles.get(i))).append("'\n");
            int duration = clamp(segments.get(i).duration, DEFAULT_SHOT_DURATION, 1, 120);
            builder.append("inpoint 0\n");
            builder.append("outpoint ").append(String.format(Locale.ROOT, "%.3f", (double) duration)).append("\n");
        }
        return builder.toString();
    }

    private String toFfmpegConcatPath(File file) {
        return file.getAbsolutePath().replace("\\", "/").replace("'", "\\'");
    }

    private void runFfmpegCommand(List<String> command, File workingDir) throws Exception {
        File logFile = new File(workingDir, "ffmpeg-" + System.nanoTime() + ".log");
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(workingDir);
        processBuilder.redirectErrorStream(true);
        processBuilder.redirectOutput(ProcessBuilder.Redirect.to(logFile));
        Process process = processBuilder.start();
        boolean finished = process.waitFor(FFMPEG_TIMEOUT_MINUTES, TimeUnit.MINUTES);
        String output = logFile.exists() ? Files.readString(logFile.toPath(), StandardCharsets.UTF_8) : "";
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("FFmpeg command timed out: " + trimProcessOutput(output));
        }
        if (process.exitValue() != 0) {
            throw new IllegalStateException("FFmpeg command failed: " + trimProcessOutput(output));
        }
    }

    private String trimProcessOutput(String output) {
        if (output == null) {
            return "";
        }
        String clean = output.trim();
        return clean.length() <= 2000 ? clean : clean.substring(clean.length() - 2000);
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
        result.setDuration((long) segments.stream().mapToInt(segment -> segment.duration).sum());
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
            item.put("duration", segment.duration);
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

    private int[] parseResolution(String resolution) {
        String value = isBlank(resolution) ? "720p" : resolution.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "1080p", "1920x1080" -> new int[]{1920, 1080};
            case "2k", "1440p", "2560x1440" -> new int[]{2560, 1440};
            case "480p", "854x480" -> new int[]{854, 480};
            default -> new int[]{1280, 720};
        };
    }

    private boolean isOriginalResolution(String resolution) {
        if (isBlank(resolution)) {
            return true;
        }
        String value = resolution.trim().toLowerCase(Locale.ROOT);
        return "original".equals(value) || "source".equals(value) || "raw".equals(value);
    }

    private double normalizeFrameRate(double frameRate) {
        if (Double.isNaN(frameRate) || Double.isInfinite(frameRate) || frameRate <= 0) {
            return DEFAULT_OUTPUT_FRAME_RATE;
        }
        return Math.max(1D, Math.min(120D, frameRate));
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

    private List<VideoShotMaterialDto> resolveVideoCandidatesByTags(String query, int topK) {
        String keyWords = cleanSearchQuery(query);
        if (isBlank(keyWords)) {
            return Collections.emptyList();
        }

        FilePathMapping condition = new FilePathMapping();
        condition.setKeyWords(keyWords);
        List<FilePathMapping> materials = filePathMappingService.selectFilePathMappingList(condition);
        if (CollectionUtils.isEmpty(materials)) {
            return Collections.emptyList();
        }

        Map<Long, FilePathMapping> uniqueVideoMap = new LinkedHashMap<>();
        for (FilePathMapping material : materials) {
            if (material != null && material.getId() > 0 && isVideo(material)) {
                uniqueVideoMap.putIfAbsent(material.getId(), material);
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

    private boolean isVideo(FilePathMapping material) {
        if (material == null) {
            return false;
        }
        String type = material.getFileType();
        if (!isBlank(type) && ("视频".equals(type.trim()) || type.toLowerCase(Locale.ROOT).contains("video")
                || VIDEO_TYPES.contains(type.toLowerCase(Locale.ROOT)))) {
            return true;
        }
        String path = firstNonBlank(material.getMinioPath(), material.getLocalPath(), material.getFileName());
        String ext = extension(path);
        return VIDEO_TYPES.contains(ext);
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

    private static class VideoOutputProfile {
        private final int width;
        private final int height;
        private final double frameRate;

        private VideoOutputProfile(int width, int height, double frameRate) {
            this.width = width;
            this.height = height;
            this.frameRate = frameRate;
        }
    }

    private static class ComposeSegment {
        private Integer shotNo;
        private Integer duration;
        private FilePathMapping material;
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
