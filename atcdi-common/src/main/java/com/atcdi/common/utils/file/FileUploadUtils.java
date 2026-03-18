package com.atcdi.common.utils.file;

import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Objects;

import com.atcdi.common.constant.HttpStatus;
import com.atcdi.common.core.domain.AjaxResult;
import org.apache.commons.io.FilenameUtils;
import org.springframework.web.multipart.MultipartFile;
import com.atcdi.common.config.AtcdiConfig;
import com.atcdi.common.constant.Constants;
import com.atcdi.common.exception.file.FileNameLengthLimitExceededException;
import com.atcdi.common.exception.file.FileSizeLimitExceededException;
import com.atcdi.common.exception.file.InvalidExtensionException;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.common.utils.uuid.Seq;

import static com.atcdi.common.utils.file.UploadFileValidateUtils.getLowerExt;

/**
 * 文件上传工具类
 *
 * @author atcdi
 */
public class FileUploadUtils
{
    /**
     * 默认大小 50M
     */
    public static final long DEFAULT_MAX_SIZE = 50 * 1024 * 1024;

    /**
     * 默认的文件名最大长度 100
     */
    public static final int DEFAULT_FILE_NAME_LENGTH = 100;

    /**
     * 默认上传的地址
     */
    private static String defaultBaseDir = AtcdiConfig.getProfile();

    public static void setDefaultBaseDir(String defaultBaseDir)
    {
        FileUploadUtils.defaultBaseDir = defaultBaseDir;
    }

    public static String getDefaultBaseDir()
    {
        return defaultBaseDir;
    }

    /**
     * 以默认配置进行文件上传
     *
     * @param file 上传的文件
     * @return 文件名称
     * @throws Exception
     */
    public static final String upload(MultipartFile file) throws IOException
    {
        try
        {
            return upload(getDefaultBaseDir(), file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION);
        }
        catch (Exception e)
        {
            throw new IOException(e.getMessage(), e);
        }
    }

    /**
     * 根据文件路径上传
     *
     * @param baseDir 相对应用的基目录
     * @param file 上传的文件
     * @return 文件名称
     * @throws IOException
     */
    public static final String upload(String baseDir, MultipartFile file) throws IOException
    {
        try
        {
            return upload(baseDir, file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION);
        }
        catch (Exception e)
        {
            throw new IOException(e.getMessage(), e);
        }
    }

    /**
     * 文件上传
     *
     * @param baseDir 相对应用的基目录
     * @param file 上传的文件
     * @param allowedExtension 上传文件类型
     * @return 返回上传成功的文件名
     * @throws FileSizeLimitExceededException 如果超出最大大小
     * @throws FileNameLengthLimitExceededException 文件名太长
     * @throws IOException 比如读写文件出错时
     * @throws InvalidExtensionException 文件校验异常
     */
    public static final String upload(String baseDir, MultipartFile file, String[] allowedExtension)
            throws FileSizeLimitExceededException, IOException, FileNameLengthLimitExceededException,
            InvalidExtensionException
    {
        int fileNamelength = Objects.requireNonNull(file.getOriginalFilename()).length();
        if (fileNamelength > FileUploadUtils.DEFAULT_FILE_NAME_LENGTH)
        {
            throw new FileNameLengthLimitExceededException(FileUploadUtils.DEFAULT_FILE_NAME_LENGTH);
        }

        assertAllowed(file, allowedExtension);

        String fileName = extractFilename(file);

        String absPath = getAbsoluteFile(baseDir, fileName).getAbsolutePath();
        file.transferTo(Paths.get(absPath));
        return getPathFileName(baseDir, fileName);
    }

    /**
     * 编码文件名
     */
    public static final String extractFilename(MultipartFile file)
    {
        return StringUtils.format("{}/{}_{}.{}", DateUtils.datePath(),
                FilenameUtils.getBaseName(file.getOriginalFilename()), Seq.getId(Seq.uploadSeqType), getExtension(file));
    }

    public static final File getAbsoluteFile(String uploadDir, String fileName) throws IOException
    {
        File desc = new File(uploadDir + File.separator + fileName);

        if (!desc.exists())
        {
            if (!desc.getParentFile().exists())
            {
                desc.getParentFile().mkdirs();
            }
        }
        return desc;
    }

    public static final String getPathFileName(String uploadDir, String fileName) throws IOException
    {
        int dirLastIndex = AtcdiConfig.getProfile().length() + 1;
        String currentDir = StringUtils.substring(uploadDir, dirLastIndex);
        return Constants.RESOURCE_PREFIX + "/" + currentDir + "/" + fileName;
    }

    /**
     * 文件大小校验
     *
     * @param file 上传的文件
     * @return
     * @throws FileSizeLimitExceededException 如果超出最大大小
     * @throws InvalidExtensionException
     */
    public static final void assertAllowed(MultipartFile file, String[] allowedExtension)
            throws FileSizeLimitExceededException, InvalidExtensionException
    {
        long size = file.getSize();
        if (size > DEFAULT_MAX_SIZE)
        {
            throw new FileSizeLimitExceededException(DEFAULT_MAX_SIZE / 1024 / 1024);
        }

        String fileName = file.getOriginalFilename();
        String extension = getExtension(file);
        if (allowedExtension != null && !isAllowedExtension(extension, allowedExtension))
        {
            if (allowedExtension == MimeTypeUtils.IMAGE_EXTENSION)
            {
                throw new InvalidExtensionException.InvalidImageExtensionException(allowedExtension, extension,
                        fileName);
            }
            else if (allowedExtension == MimeTypeUtils.FLASH_EXTENSION)
            {
                throw new InvalidExtensionException.InvalidFlashExtensionException(allowedExtension, extension,
                        fileName);
            }
            else if (allowedExtension == MimeTypeUtils.MEDIA_EXTENSION)
            {
                throw new InvalidExtensionException.InvalidMediaExtensionException(allowedExtension, extension,
                        fileName);
            }
            else if (allowedExtension == MimeTypeUtils.VIDEO_EXTENSION)
            {
                throw new InvalidExtensionException.InvalidVideoExtensionException(allowedExtension, extension,
                        fileName);
            }
            else
            {
                throw new InvalidExtensionException(allowedExtension, extension, fileName);
            }
        }
    }

    /**
     * 判断MIME类型是否是允许的MIME类型
     *
     * @param extension
     * @param allowedExtension
     * @return
     */
    public static final boolean isAllowedExtension(String extension, String[] allowedExtension)
    {
        for (String str : allowedExtension)
        {
            if (str.equalsIgnoreCase(extension))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * 获取文件名的后缀
     *
     * @param file 表单文件
     * @return 后缀名
     */
    public static final String getExtension(MultipartFile file)
    {
        String extension = FilenameUtils.getExtension(file.getOriginalFilename());
        if (StringUtils.isEmpty(extension))
        {
            extension = MimeTypeUtils.getExtension(Objects.requireNonNull(file.getContentType()));
        }
        return extension;
    }

    public static final AjaxResult validateChunkMergeWhitelist(String fileName, String contentType) {
        if (StringUtils.isEmpty(fileName)) {
            return AjaxResult.error(HttpStatus.WARN, "文件名不能为空，无法校验文件类型");
        }

        // 1. 获取文件后缀（小写）
        String ext = getLowerExt(fileName);

        // 2. 后缀白名单校验
        if (!FileUploadUtils.isAllowedExtension(ext, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION)) {
            return AjaxResult.error(HttpStatus.WARN,
                    "不支持的文件类型：" + fileName + "，仅允许：" + String.join(",", MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION));
        }

        // 3. contentType 非空校验
        if (StringUtils.isEmpty(contentType)) {
            return AjaxResult.error(HttpStatus.WARN, "contentType 不能为空，无法校验文件类型");
        }
        String ct = contentType.toLowerCase(Locale.ROOT);

        // 4. 【完整版精确匹配】后缀 ↔ Content-Type 一一对应校验
        boolean isValidContentType = switch (ext) {
            // 图片
            case "jpeg", "jpg" -> "image/jpeg".equals(ct);
            case "png" -> "image/png".equals(ct);
            case "bmp" -> "image/bmp".equals(ct);
            case "gif" -> "image/gif".equals(ct);

            // 视频
            case "mp4" -> "video/mp4".equals(ct);
            case "mov" -> "video/quicktime".equals(ct);
            case "avi" -> "video/x-msvideo".equals(ct);
            case "mkv" -> "video/x-matroska".equals(ct);
            case "flv" -> "video/x-flv".equals(ct);
            case "m4v" -> "video/x-m4v".equals(ct);

            // 文档
            case "doc" -> "application/msword".equals(ct);
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equals(ct);
            case "pdf" -> "application/pdf".equals(ct);
            case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation".equals(ct);

            // 不支持的后缀
            default -> false;
        };

        if (!isValidContentType) {
            return AjaxResult.error(HttpStatus.WARN,
                    "文件类型不匹配：后缀=" + ext + "，Content-Type=" + contentType);
        }

        // 全部校验通过
        return null;
    }
}
