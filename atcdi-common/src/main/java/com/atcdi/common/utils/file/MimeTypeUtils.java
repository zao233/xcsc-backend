package com.atcdi.common.utils.file;

/**
 * 媒体类型工具类
 *
 * @author atcdi
 */
public class MimeTypeUtils
{
    public static final String IMAGE_PNG = "image/png";

    public static final String IMAGE_JPG = "image/jpg";

    public static final String IMAGE_JPEG = "image/jpeg";

    public static final String IMAGE_BMP = "image/bmp";

    public static final String IMAGE_GIF = "image/gif";

    /**
     * 图片扩展名白名单：jpeg / jpg / png / bmp / gif
     */
    public static final String[] IMAGE_EXTENSION = { "jpeg", "jpg", "png", "bmp", "gif" };

    /**
     * 兼容常量（历史逻辑可能会引用）
     *
     * flv 仅保留在视频扩展名白名单中；此处不再作为 flash 单独类型。
     */
    public static final String[] FLASH_EXTENSION = { "flv" };

    /**
     * 兼容常量（历史逻辑可能会引用）
     *
     * 仅保留与当前允许上传的视频扩展名一致的集合。
     */
    public static final String[] MEDIA_EXTENSION = { "mp4", "mov", "avi", "mkv", "flv", "m4v" };

    /**
     * 视频扩展名白名单：mp4 / mov / avi / mkv / flv / m4v
     */
    public static final String[] VIDEO_EXTENSION = { "mp4", "mov", "avi", "mkv", "flv", "m4v" };

    /**
     * 上传文件扩展名白名单：
     * - 图片：jpeg / jpg / png / bmp / gif
     * - 视频：mp4 / mov / avi / mkv / flv / m4v
     * - 文档：docx / doc / pdf / pptx
     */
    public static final String[] DEFAULT_ALLOWED_EXTENSION = {
            // 图片
            "jpeg", "jpg", "png", "bmp", "gif",
            // 视频
            "mp4", "mov", "avi", "mkv", "flv", "m4v",
            // 文档
            "docx", "doc", "pdf", "pptx" };

    public static String getExtension(String prefix)
    {
        switch (prefix)
        {
            case IMAGE_PNG:
                return "png";
            case IMAGE_JPG:
                return "jpg";
            case IMAGE_JPEG:
                return "jpeg";
            case IMAGE_BMP:
                return "bmp";
            case IMAGE_GIF:
                return "gif";
            default:
                return "";
        }
    }
}
