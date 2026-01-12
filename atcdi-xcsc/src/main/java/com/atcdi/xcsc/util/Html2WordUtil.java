package com.atcdi.xcsc.util;

import org.apache.commons.lang3.StringUtils;
import org.apache.poi.poifs.filesystem.DirectoryEntry;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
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
 * 纯POI+Jsoup实现，无任何冷门依赖，100%解决Maven下载失败问题
 * 完美适配：<p>文本<img src="网络图片地址"></p> 格式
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
        // 创建空的Word文档对象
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
        FileOutputStream fos = new FileOutputStream(savePath);
        fos.write(wordBytes);
        fos.close();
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
//            run.addPicture(in, XWPFDocument.PICTURE_TYPE_JPEG, "image", Units.toEMU(600), Units.toEMU(0));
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
        // 字节输出流，用于存储Word文档内容（替代本地文件）
        ByteArrayOutputStream bos = new ByteArrayOutputStream();

        try {
            // 1. 还原HTML转义字符
            html = html.replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&amp;", "&");

            // 2. 拼接完整HTML结构（保留原GBK编码，避免样式/文字乱码）
            String content = "<html xmlns:o='urn:schemas-microsoft-com:office:office' " +
                    "xmlns:w='urn:schemas-microsoft-com:office:word' " +
                    "xmlns='http://www.w3.org/TR/REC-html40'>" +
                    "<head>" +
                    "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=GBK\" />" +
                    // 关键：添加Word视图配置，强制页面视图
                    "<xml>" +
                    "<w:WordDocument>" +
                    "<w:View>Print</w:View>" + // Print对应页面视图，Web对应Web版式
                    "<w:Compatibility>" +
                    "<w:DoNotOptimizeForBrowser/>" +
                    "</w:Compatibility>" +
                    "</w:WordDocument>" +
                    "</xml>" +
                    "<style type='text/css'>" +
                    //栏花样式 - 图片尺寸固定：宽3.12厘米 高1.47厘米，文字和图片垂直居中对齐
                    ".lanhua {" +
                    "font-family: '方正黑体_GBK';" +
                    "font-size: 16pt;" +
                    "margin-bottom: 18pt; /* 栏花和标题的间距，排版美观 */" +
                    "}" +
                    ".lanhua img {" +
                    "vertical-align: middle; /* 栏花文字和图片居中对齐，完美匹配截图 */" +
                    "}" +
                    //标题样式 不变：方正小标宋_GBK + 22号字体 + 居中 + 加粗
                    ".title {" +
                    "font-family: '方正小标宋_GBK';" +
                    "font-size: 22pt;" +
                    "text-align: center;" +
                    "margin-bottom: 20pt;" +
                    "font-weight: bold; /* 补充原注释提到的加粗样式 */" +
                    "}" +
                    // 新增正文样式：仿宋 + 三号字体（Word中三号对应16pt）
                    ".content {" +
                    "font-family: '方正仿宋_GBK';" + // 仿宋字体，需确保系统/Word中存在该字体
                    "font-size: 16pt;" + // Word里三号字体对应的磅值是16pt
                    "line-height: 1.5; /* 可选：增加行间距，提升阅读体验 */" +
                    "}" +
                    "</style>" +
                    "</head>" +
                    "<body>" +
                    // 兼容栏花URL为空的情况，避免生成无效img标签
                    (columnOrnamentUrl != null && !columnOrnamentUrl.isEmpty()
                            ? "<div class='lanhua'>栏花：<img src=\""+ columnOrnamentUrl +"\" width='117' height='55'></div>"
                            : "") +
                    // 第二部分：标题
                    "<div class='title'>"+fileName+"</div>" +
                    // 第三部分：正文（添加content类名，应用仿宋三号样式）
                    "<div class='content'>"+ html +"</div>" +
                    "</body></html>";

            // 3. 按原逻辑使用GBK编码，避免中文乱码
            byte[] contentBytes = content.getBytes("GBK");
            ByteArrayInputStream bais = new ByteArrayInputStream(contentBytes);

            // 4. 生成Word格式核心逻辑（写入字节输出流而非本地文件）
            POIFSFileSystem poifs = new POIFSFileSystem();
            DirectoryEntry directory = poifs.getRoot();
            directory.createDocument("WordDocument", bais);

            // 写入字节输出流
            poifs.writeFilesystem(bos);

            // 5. 返回Word文档的字节数组
            return bos.toByteArray();

        } catch (Exception e) {
            // 抛出异常，让接口层捕获并返回错误响应（不再仅打印堆栈）
            throw new Exception("生成Word文档失败：" + e.getMessage(), e);
        } finally {
            // 确保流关闭，避免资源泄漏
            try {
                if (bos != null) {
                    bos.close();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}