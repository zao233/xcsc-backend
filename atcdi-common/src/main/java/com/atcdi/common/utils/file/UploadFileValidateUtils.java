package com.atcdi.common.utils.file;

import com.atcdi.common.constant.HttpStatus;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.utils.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

/**
 * 文件上传类型校验工具（后缀 + Content-Type 双校验）
 *
 * 约束：
 * - 禁止在此处维护散落的“白名单常量集合”，统一复用 {@link MimeTypeUtils} 与 {@link FileUploadUtils}。
 * - Content-Type 来自客户端，不能作为唯一依据，因此必须配合后缀/扩展名校验。
 */
public final class UploadFileValidateUtils {

    private UploadFileValidateUtils() {
    }

    public static boolean isImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return false;
        }
        // 统一：扩展名解析规则复用 FileUploadUtils.getExtension（优先 originalFilename，无后缀再走 MimeTypeUtils 映射）
        String ext = safeLower(FileUploadUtils.getExtension(file));
        String ct = safeLower(file.getContentType());
        boolean extOk = FileUploadUtils.isAllowedExtension(ext, MimeTypeUtils.IMAGE_EXTENSION);
        // 兼容：保持既有对外行为——仍要求 contentType 以 image/ 开头
        return extOk && ct != null && ct.startsWith("image/");
    }

    public static boolean isDocOrDocx(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return false;
        }
        String ext = safeLower(FileUploadUtils.getExtension(file));
        String ct = safeLower(file.getContentType());
        boolean extOk = "doc".equals(ext) || "docx".equals(ext);
        // 兼容：保留对 application/octet-stream 的容错
        boolean ctOk = ct != null && (
                "application/msword".equals(ct)
                        || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equals(ct)
                        || "application/octet-stream".equals(ct)
        );
        return extOk && ctOk;
    }

    public static boolean isPdfOrImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return false;
        }
        String ext = safeLower(FileUploadUtils.getExtension(file));
        String ct = safeLower(file.getContentType());
        boolean isPdf = "pdf".equals(ext) && "application/pdf".equals(ct);
        boolean isImg = isImage(file);
        return isPdf || isImg;
    }

    public static String getContentType(MultipartFile file) {
        return file == null ? null : file.getContentType();
    }

    /**
     * 兼容保留：外部若依赖该方法，继续提供小写后缀（不改变原有行为）。
     */
    public static String getLowerExt(String filename) {
        if (filename == null) {
            return "";
        }
        String name = filename.trim();
        int idx = name.lastIndexOf('.');
        if (idx < 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String safeLower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }


}
