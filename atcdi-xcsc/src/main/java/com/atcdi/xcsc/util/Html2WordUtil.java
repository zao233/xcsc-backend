package com.atcdi.xcsc.util;

import org.apache.commons.lang3.StringUtils;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.apache.poi.common.usermodel.PictureType;

/**
 * HTML(图文) 转 Word 工具类
 * 修复：生成标准docx格式，兼容Microsoft Word和WPS
 */
public class Html2WordUtil {

    /**
     * 核心方法1：HTML转Word字节数组 【SpringBoot项目优先使用】
     * 无文件落地，直接返回前端下载，效率最高，无临时文件垃圾
     * @param htmlContent 带图片的HTML内容
     * @return word字节数组
     */
    public static byte[] convertHtmlToWordBytes(String htmlContent) throws Exception {
        if (StringUtils.isBlank(htmlContent)) {
            throw new IllegalArgumentException("HTML内容不能为空！");
        }
        // 创建空的Word文档对象（标准docx格式）
        XWPFDocument wordDoc = new XWPFDocument();
        // 解析HTML内容
        parseHtmlToDoc(wordDoc, htmlContent);

        // 写入字节数组
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        wordDoc.write(bos);
        byte[] result = bos.toByteArray();
        // 关闭流
        bos.close();
        wordDoc.close();
        return result;
    }

    /**
     * 核心方法2：HTML转Word并保存到本地/服务器磁盘
     * @param htmlContent 带图片的HTML内容
     * @param savePath 保存路径 例：D:/test/导出文档.docx 或 /usr/local/file/图文.docx
     */
    public static void convertHtmlToWordFile(String htmlContent, String savePath) throws Exception {
        byte[] wordBytes = convertHtmlToWordBytes(htmlContent);
        // 确保父目录存在
        File saveFile = new File(savePath);
        File parentDir = saveFile.getParentFile();
        if (!parentDir.exists()) {
            parentDir.mkdirs();
        }
        try (FileOutputStream fos = new FileOutputStream(saveFile)) {
            fos.write(wordBytes);
        }
    }

    /**
     * 核心解析逻辑：Jsoup解析HTML，把文本和图片写入Word
     */
    private static void parseHtmlToDoc(XWPFDocument wordDoc, String htmlContent) throws Exception {
        // Jsoup解析HTML
        Document jsoupDoc = Jsoup.parse(htmlContent);
        Element body = jsoupDoc.body();
        // 遍历所有节点
        for (Node node : body.childNodes()) {
            // 创建Word段落
            XWPFParagraph paragraph = wordDoc.createParagraph();
            paragraph.setAlignment(ParagraphAlignment.LEFT);
            XWPFRun run = paragraph.createRun();
            // 设置默认文字样式（可自定义：字体、大小、颜色）
            run.setFontFamily("宋体");
            run.setFontSize(12);
            run.setColor("000000");
            // 解析节点内容：文本/图片
            parseNode(run, node);
        }
    }

    /**
     * 递归解析HTML节点，区分 文本节点 和 图片节点
     */
    private static void parseNode(XWPFRun run, Node node) throws Exception {
        // 处理【纯文本】
        if (node instanceof TextNode) {
            String text = ((TextNode) node).text().trim();
            if (StringUtils.isNotBlank(text)) {
                run.setText(text);
            }
        }

        // 处理【元素节点】
        if (node instanceof Element) {
            Element ele = (Element) node;
            // 处理img图片标签 【重点适配你的网络图片】
            if ("img".equalsIgnoreCase(ele.tagName())) {
                String imgSrc = ele.attr("src");
                if (StringUtils.isNotBlank(imgSrc)) {
                    // 下载网络图片并插入Word
                    insertNetImageToRun(run, imgSrc);
                }
            }
            // 递归解析子节点（兼容多层嵌套）
            for (Node child : ele.childNodes()) {
                parseNode(run, child);
            }
        }
    }

    /**
     * 下载网络图片并插入到Word的当前段落中
     * @param run Word的文本运行对象
     * @param imgUrl 图片的网络地址（内网/外网都支持）
     */
    private static void insertNetImageToRun(XWPFRun run, String imgUrl) throws Exception {
        URL url = new URL(imgUrl);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        // 设置请求超时和读取超时
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        conn.setRequestMethod("GET");
        // 解决部分服务器拒绝访问的问题
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");

        // 读取图片流并插入Word
        try (InputStream in = conn.getInputStream()) {
            // 图片宽度：600px（可自定义），高度自动等比例缩放，防止变形
            run.addPicture(in, PictureType.JPEG, "image", Units.toEMU(600), Units.toEMU(0));
        } finally {
            conn.disconnect();
        }
    }


    /**
     * 适配接口层的HTML转Word方法，返回Word文档的字节数组（不再写入本地文件）
     * @param html 正文HTML内容
     * @param fileName Word文档标题（文件名）
     * @param columnOrnamentUrl 栏花图片URL
     * @return Word文档的字节数组，供接口返回给前端下载
     * @throws Exception 抛出异常，让接口层统一处理
     */
    public static byte[] createWordForHtml(String html, String fileName, String columnOrnamentUrl) throws Exception {
        // 创建标准的XWPFDocument（docx格式）
        XWPFDocument wordDoc = new XWPFDocument();

        try {
            // 1. 还原HTML转义字符
            html = html.replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&amp;", "&");

            // 2. 构建完整的文档内容（栏花 + 标题 + 正文）
            // 2.1 处理栏花
            if (StringUtils.isNotBlank(columnOrnamentUrl)) {
                XWPFParagraph lanhuaPara = wordDoc.createParagraph();
                lanhuaPara.setAlignment(ParagraphAlignment.LEFT);
                XWPFRun lanhuaRun = lanhuaPara.createRun();
                // 设置栏花文字样式
                lanhuaRun.setFontFamily("方正黑体_GBK");
                lanhuaRun.setFontSize(16);
                lanhuaRun.setText("栏花：");
                // 插入栏花图片（尺寸：宽117px 高55px）
                insertNetImageToRun(lanhuaRun, columnOrnamentUrl, 117, 55);
                // 设置栏花段落间距
                lanhuaPara.setSpacingAfter(18 * 20); // 18pt对应20*18 EMU
            }

            // 2.2 处理标题
            XWPFParagraph titlePara = wordDoc.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            // 设置标题样式
            titleRun.setFontFamily("方正小标宋_GBK");
            titleRun.setFontSize(22);
            titleRun.setBold(true);
            titleRun.setText(fileName);
            // 设置标题段落间距
            titlePara.setSpacingAfter(20 * 20); // 20pt对应20*20 EMU

            // 2.3 处理正文
            XWPFParagraph contentPara = wordDoc.createParagraph();
            contentPara.setAlignment(ParagraphAlignment.LEFT);
            XWPFRun contentRun = contentPara.createRun();
            // 设置正文样式
            contentRun.setFontFamily("方正仿宋_GBK");
            contentRun.setFontSize(16); // 三号字体对应16pt
            contentRun.setColor("000000");
            // 解析正文HTML并插入
            Document jsoupDoc = Jsoup.parse(html);
            for (Node node : jsoupDoc.body().childNodes()) {
                parseNode(contentRun, node);
            }

            // 3. 写入字节数组并返回
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wordDoc.write(bos);
            byte[] result = bos.toByteArray();
            bos.close();
            return result;

        } catch (Exception e) {
            throw new Exception("生成Word文档失败：" + e.getMessage(), e);
        } finally {
            // 确保文档对象关闭
            if (wordDoc != null) {
                wordDoc.close();
            }
        }
    }

    /**
     * 重载方法：插入指定尺寸的图片
     * @param run Word运行对象
     * @param imgUrl 图片URL
     * @param width 宽度(px)
     * @param height 高度(px)
     */
    private static void insertNetImageToRun(XWPFRun run, String imgUrl, int width, int height) throws Exception {
        URL url = new URL(imgUrl);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");

        try (InputStream in = conn.getInputStream()) {
            run.addPicture(in, PictureType.JPEG, "image", Units.toEMU(width), Units.toEMU(height));
        } finally {
            conn.disconnect();
        }
    }
}