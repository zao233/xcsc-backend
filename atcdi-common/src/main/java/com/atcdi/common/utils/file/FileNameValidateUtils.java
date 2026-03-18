package com.atcdi.common.utils.file;

import com.atcdi.common.exception.ServiceException;
import com.atcdi.common.utils.StringUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 文件名合法性校验工具（用于“文件修改/重命名”等非上传场景）。
 *
 * 约束：
 * - 必须拒绝空文件名、超长文件名。
 * - 必须基于最后一个 '.' 解析后缀，防止双后缀绕过（a.pdf.exe 识别为 exe）。
 * - 后缀必须命中白名单（严格匹配小写）。
 */
public final class FileNameValidateUtils {

    private FileNameValidateUtils() {
    }

    /**
     * 文件名后缀白名单：jpg/png/jpeg/gif/mp4/mp3/docx/xlsx/pdf。
     */
    public static final Set<String> ALLOWED_FILE_EXTENSIONS = new HashSet<>(Arrays.asList(
            "jpg", "png", "jpeg", "gif",
            "mp4", "mp3",
            "docx", "xlsx", "pdf"
    ));

    /**
     * 校验文件名与后缀白名单。
     *
     * @param fileName 目标文件名（应包含后缀）
     */
    public static void assertValidFileNameAndExtension(String fileName) {
        if (StringUtils.isBlank(fileName)) {
            throw new ServiceException("文件名不能为空");
        }
        String trimmed = fileName.trim();
        if (trimmed.length() > FileUploadUtils.DEFAULT_FILE_NAME_LENGTH) {
            throw new ServiceException("文件名长度超限，最大允许：" + FileUploadUtils.DEFAULT_FILE_NAME_LENGTH);
        }

        String ext = getLowerExtensionByLastDot(trimmed);
        if (StringUtils.isBlank(ext)) {
            throw new ServiceException("文件后缀不能为空");
        }
        if (!ALLOWED_FILE_EXTENSIONS.contains(ext)) {
            throw new ServiceException("不支持的文件类型：" + ext);
        }
    }

    /**
     * 仅按最后一个 '.' 提取后缀并转小写；无 '.' 或 '.' 在末尾返回空串。
     */
    public static String getLowerExtensionByLastDot(String fileName) {
        if (fileName == null) {
            return "";
        }
        String name = fileName.trim();
        int idx = name.lastIndexOf('.');
        if (idx < 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
