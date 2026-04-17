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
import java.net.URLEncoder;
import org.apache.poi.common.usermodel.PictureType;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;


/**
 * HTML(图文) 转 Word 工具类
*/
@Component
public class Html2WordUtil {
    // 注入使用
    @Autowired
    private AnnotationFileComponent annotationFileComponent;

    // 正则表达式匹配style中的属性值
//    private static final Pattern PATTERN_TEXT_INDENT = Pattern.compile("text-indent\\s*:\\s*(\\d+(?:\\.\\d+)?)\\s*pt");
    private static final Pattern PATTERN_FONT_SIZE = Pattern.compile("font-size\\s*:\\s*(\\d+(?:\\.\\d+)?)\\s*px");
    private static final Pattern PATTERN_FONT_FAMILY = Pattern.compile("font-family\\s*:\\s*['\"]?([^;'\"]+)['\"]?");
    private static final Pattern PATTERN_TEXT_ALIGN = Pattern.compile("text-align\\s*:\\s*([^;]+)");
    // 新增：支持匹配 em/pt 两种单位的首行缩进（如 2em、10pt）
    private static final Pattern PATTERN_TEXT_INDENT = Pattern.compile("text-indent:\\s*([0-9.]+)(em|pt)");
    // Word中 1em ≈ 12pt（常规字体大小下的通用换算，可根据实际字体调整）
    private static final float EM_TO_PT = 12f;
    // 1pt = 20 Twip（Word的缩进最小单位）
    private static final float PT_TO_TWIP = 20f;
    /**
     * 核心方法1：HTML转Word字节数组 【SpringBoot项目优先使用】
     * 无文件落地，直接返回前端下载，效率最高，无临时文件垃圾
     * @param htmlContent 带图片的HTML内容
     * @return word字节数组
     */
    public byte[] convertHtmlToWordBytes(String htmlContent) throws Exception {
        if (StringUtils.isBlank(htmlContent)) {
            throw new IllegalArgumentException("HTML内容不能为空！");
        }
        // 创建空的Word文档对象（标准docx格式）
        XWPFDocument wordDoc = new XWPFDocument();
        // 解析HTML内容（修复换行问题）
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
    public void convertHtmlToWordFile(String htmlContent, String savePath) throws Exception {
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
     * 核心解析逻辑：Jsoup解析HTML，把文本和图片写入Word（修复换行问题）
     */
    private void parseHtmlToDoc(XWPFDocument wordDoc, String htmlContent) throws Exception {
        // Jsoup解析HTML
        Document jsoupDoc = Jsoup.parse(htmlContent);
        Element body = jsoupDoc.body();
        // 遍历所有节点（为每个块级元素创建独立段落）
        parseNodesToDoc(wordDoc, body.childNodes());
    }

    /**
     * 递归解析节点列表，为块级元素创建新段落，保留换行格式
     */
    private void parseNodesToDoc(XWPFDocument wordDoc, Iterable<Node> nodes) throws Exception {
        XWPFParagraph currentParagraph = null;
        XWPFRun currentRun = null;

        for (Node node : nodes) {
            // 处理块级元素：p、div、br、h1-h6等
            if (node instanceof Element) {
                Element ele = (Element) node;
                String tagName = ele.tagName().toLowerCase();

                // 1. 处理换行标签 <br>
                if ("br".equals(tagName)) {
                    if (currentRun != null) {
                        currentRun.addBreak(); // 添加Word换行符
                    }
                    continue;
                }

                // 2. 处理图片标签（单独处理，适配居中样式）
                if ("img".equals(tagName)) {
                    handleImageNode(wordDoc, ele, currentParagraph, currentRun);
                    continue;
                }

                // 3. 处理块级容器：p、div、h1-h6等（创建新段落）
                if (isBlockElement(tagName)) {
                    // 创建新段落
                    currentParagraph = wordDoc.createParagraph();

                    // 解析段落样式：对齐方式 + 首行缩进
                    parseParagraphStyle(currentParagraph, ele);

                    currentRun = currentParagraph.createRun();
                    // 设置默认文字样式：方正仿宋_GBK 三号（16pt）
                    currentRun.setFontFamily("方正仿宋_GBK");
                    currentRun.setFontSize(16); // 三号字体对应16磅
                    currentRun.setColor("000000");

                    // 处理标题标签的样式（标题样式优先级高于正文）
                    setHeadingStyle(currentRun, tagName);

                    // 解析行内样式并覆盖默认样式
                    parseInlineStyle(currentRun, ele);

                    // 递归解析块级元素内的子节点
                    parseNode(wordDoc, currentParagraph, currentRun, ele);

                    // 块级元素结束后添加段落间距
                    currentParagraph.setSpacingAfter(12 * 20); // 12pt间距
                    continue;
                }

                // 4. 处理行内元素：span等（排除img，已单独处理）
                if (currentRun == null) {
                    // 如果还没有段落，先创建默认段落
                    currentParagraph = wordDoc.createParagraph();
                    currentParagraph.setAlignment(ParagraphAlignment.LEFT);
                    currentRun = currentParagraph.createRun();
                    // 设置默认文字样式：方正仿宋_GBK 三号（16pt）
                    currentRun.setFontFamily("方正仿宋_GBK");
                    currentRun.setFontSize(16); // 三号字体对应16磅
                    currentRun.setColor("000000");
                }

                // 解析行内元素样式
                parseInlineStyle(currentRun, ele);

                parseNode(wordDoc, currentParagraph, currentRun, ele);
            }

            // 处理纯文本节点
            else if (node instanceof TextNode) {
                if (currentRun == null) {
                    // 如果还没有段落，先创建默认段落
                    currentParagraph = wordDoc.createParagraph();
                    currentParagraph.setAlignment(ParagraphAlignment.LEFT);
                    currentRun = currentParagraph.createRun();
                    // 设置默认文字样式：方正仿宋_GBK 三号（16pt）
                    currentRun.setFontFamily("方正仿宋_GBK");
                    currentRun.setFontSize(16); // 三号字体对应16磅
                    currentRun.setColor("000000");
                }
                parseNode(wordDoc, currentParagraph, currentRun, node);
            }
        }
    }

    /**
     * 解析段落样式：text-align（对齐）、text-indent（首行缩进）
     */
    private void parseParagraphStyle(XWPFParagraph paragraph, Element ele) {
        String style = ele.attr("style") == null ? "" : ele.attr("style").toLowerCase();

        // 1. 解析对齐方式（新增对justify的处理）
        ParagraphAlignment alignment = getParagraphAlignment(ele);
        paragraph.setAlignment(alignment);

        // 2. 解析首行缩进（支持em/pt两种单位）
        Matcher matcher = PATTERN_TEXT_INDENT.matcher(style);
        if (matcher.find()) {
            try {
                // 提取数值和单位（如 2 + em，10 + pt）
                float indentValue = Float.parseFloat(matcher.group(1));
                String unit = matcher.group(2);

                float indentPt;
                // 区分单位：em转pt，pt直接使用
                if ("em".equals(unit)) {
                    indentPt = indentValue * EM_TO_PT;
                } else { // pt
                    indentPt = indentValue;
                }

                // 转换为Word的Twip单位
                int indentTwip = (int) (indentPt * PT_TO_TWIP);
                paragraph.setIndentationFirstLine(indentTwip);
            } catch (NumberFormatException e) {
                // 解析失败使用默认值
                paragraph.setIndentationFirstLine(0);
            }
        }
    }



    /**
     * 解析行内样式：font-size、font-family
     */
    private void parseInlineStyle(XWPFRun run, Element ele) {
        String style = ele.attr("style").toLowerCase();

        // 1. 解析字体大小（font-size）
        Matcher fontSizeMatcher = PATTERN_FONT_SIZE.matcher(style);
        if (fontSizeMatcher.find()) {
            try {
                int fontSize = Integer.parseInt(fontSizeMatcher.group(1));
                run.setFontSize(fontSize);
            } catch (NumberFormatException e) {
                // 解析失败保留默认值
            }
        }

        // 2. 解析字体（font-family）
        Matcher fontFamilyMatcher = PATTERN_FONT_FAMILY.matcher(style);
        if (fontFamilyMatcher.find()) {
            String fontFamily = fontFamilyMatcher.group(1).trim();
            // 字体名称映射（适配常见中文字体）
            fontFamily = mapFontFamily(fontFamily);
            if (StringUtils.isNotBlank(fontFamily)) {
                run.setFontFamily(fontFamily);
            }
        }
    }

    /**
     * 字体名称映射：将HTML中的字体名转换为Word支持的字体名
     */
    private String mapFontFamily(String fontFamily) {
        if (fontFamily.contains("仿宋")) {
            return "方正仿宋_GBK";
        } else if (fontFamily.contains("黑体")) {
            return "方正黑体_GBK";
        } else if (fontFamily.contains("宋体")) {
            return "宋体";
        } else if (fontFamily.contains("微软雅黑")) {
            return "微软雅黑";
        } else if (fontFamily.contains("小标宋")) {
            return "方正小标宋_GBK";
        }
        return fontFamily;
    }

    /**
     * 处理图片节点，适配居中样式
     */
    private void handleImageNode(XWPFDocument wordDoc, Element imgEle, XWPFParagraph currentPara, XWPFRun currentRun) throws Exception {
        String imgSrc = imgEle.attr("src");
        if (StringUtils.isBlank(imgSrc)) {
            return;
        }

        // 判断图片是否需要居中
        boolean isCenter = isImageCenterAligned(imgEle);

        XWPFParagraph imgPara;
        XWPFRun imgRun;

        if (isCenter) {
            // 居中图片：创建独立段落并设置居中
            imgPara = wordDoc.createParagraph();
            imgPara.setAlignment(ParagraphAlignment.CENTER);
            imgRun = imgPara.createRun();
            // 设置图片段落的间距
            imgPara.setSpacingBefore(6 * 20);
            imgPara.setSpacingAfter(6 * 20);
        } else {
            // 非居中图片：使用当前段落
            if (currentRun == null) {
                imgPara = wordDoc.createParagraph();
                imgPara.setAlignment(ParagraphAlignment.LEFT);
                imgRun = imgPara.createRun();
                // 设置默认文字样式
                imgRun.setFontFamily("方正仿宋_GBK");
                imgRun.setFontSize(16);
                imgRun.setColor("000000");
            } else {
                imgPara = currentPara;
                imgRun = currentRun;
            }
        }

        // 插入图片
        String imgUrl = imgEle.attr("src");
        // 获取图片宽高（优先使用HTML中设置的尺寸）
        int width = getImageSize(imgEle.attr("width"), 300);
        int height = getImageSize(imgEle.attr("height"), 200);

        insertNetImageToRun(imgRun, imgUrl, width, height);
    }

    /**
     * 判断图片是否居中对齐
     */
    private boolean isImageCenterAligned(Element imgEle) {
        // 1. 检查图片自身的style属性
        String style = imgEle.attr("style").toLowerCase();
        if (style.contains("text-align:center") || style.contains("margin:auto") ||
                style.contains("margin-left:auto") || style.contains("margin-right:auto")) {
            return true;
        }

        // 2. 检查图片的class属性（简单适配常见的居中类名）
        String className = imgEle.attr("class").toLowerCase();
        if (className.contains("center") || className.contains("text-center") ||
                className.contains("mx-auto")) {
            return true;
        }

        // 3. 检查父级元素的样式
        Element parent = imgEle.parent();
        while (parent != null) {
            String parentStyle = parent.attr("style").toLowerCase();
            String parentClass = parent.attr("class").toLowerCase();

            if (parentStyle.contains("text-align:center") ||
                    parentClass.contains("center") || parentClass.contains("text-center")) {
                return true;
            }

            // 只向上查找两级，避免过度递归
            if (parent.tagName().equals("body") || parent.tagName().equals("html")) {
                break;
            }
            parent = parent.parent();
        }

        // 4. 检查图片是否有align属性
        String align = imgEle.attr("align").toLowerCase();
        if ("center".equals(align)) {
            return true;
        }

        return false;
    }

    /**
     * 获取图片尺寸（处理px单位和纯数字）
     */
    private int getImageSize(String sizeAttr, int defaultValue) {
        if (StringUtils.isBlank(sizeAttr)) {
            return defaultValue;
        }
        // 移除px单位
        String size = sizeAttr.replace("px", "").trim();
        try {
            return Integer.parseInt(size);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /**
     * 获取段落对齐方式
     */
//    private static ParagraphAlignment getParagraphAlignment(Element ele) {
//        String style = ele.attr("style").toLowerCase();
//        String className = ele.attr("class").toLowerCase();
//
//        Matcher alignMatcher = PATTERN_TEXT_ALIGN.matcher(style);
//        if (alignMatcher.find()) {
//            String align = alignMatcher.group(1).trim();
//            if ("center".equals(align)) {
//                return ParagraphAlignment.CENTER;
//            } else if ("right".equals(align)) {
//                return ParagraphAlignment.RIGHT;
//            } else if ("left".equals(align)) {
//                return ParagraphAlignment.LEFT;
//            }
//        }
//
//        if (className.contains("text-center") || className.contains("center")) {
//            return ParagraphAlignment.CENTER;
//        } else if (className.contains("text-right") || className.contains("right")) {
//            return ParagraphAlignment.RIGHT;
//        } else {
//            return ParagraphAlignment.LEFT;
//        }
//    }
    private ParagraphAlignment getParagraphAlignment(Element ele) {
        // 从style或单独的align属性获取对齐方式
        String align = ele.attr("align") == null ? "" : ele.attr("align").toLowerCase();
        if (align.isEmpty() && ele.hasAttr("style")) {
            String style = ele.attr("style").toLowerCase();
            Matcher alignMatcher = Pattern.compile("text-align:\\s*([a-z]+)").matcher(style);
            if (alignMatcher.find()) {
                align = alignMatcher.group(1);
            }
        }

        // 匹配所有对齐方式，新增justify
        switch (align) {
            case "left":
                return ParagraphAlignment.LEFT;
            case "center":
                return ParagraphAlignment.CENTER;
            case "right":
                return ParagraphAlignment.RIGHT;
            case "justify": // 两端对齐
                return ParagraphAlignment.BOTH;
            default:
                return ParagraphAlignment.LEFT; // 默认左对齐
        }
    }

    /**
     * 判断是否为HTML块级元素
     */
    private boolean isBlockElement(String tagName) {
        return "p".equals(tagName) || "div".equals(tagName) ||
                "h1".equals(tagName) || "h2".equals(tagName) ||
                "h3".equals(tagName) || "h4".equals(tagName) ||
                "h5".equals(tagName) || "h6".equals(tagName) ||
                "ul".equals(tagName) || "ol".equals(tagName) ||
                "li".equals(tagName);
    }

    /**
     * 设置标题标签的样式
     */
    private static void setHeadingStyle(XWPFRun run, String tagName) {
        switch (tagName) {
            case "h1":
                run.setFontSize(24);
                run.setBold(true);
                break;
            case "h2":
                run.setFontSize(22);
                run.setBold(true);
                break;
            case "h3":
                run.setFontSize(20);
                run.setBold(true);
                break;
            case "h4":
                run.setFontSize(18);
                run.setBold(true);
                break;
            case "h5":
                run.setFontSize(16);
                run.setBold(true);
                break;
            case "h6":
                run.setFontSize(14);
                run.setBold(true);
                break;
            default:
                // 保持正文样式：方正仿宋_GBK 三号
                run.setFontFamily("方正仿宋_GBK");
                run.setFontSize(16);
                break;
        }
    }

    /**
     * 递归解析HTML节点，区分 文本节点、图片节点、换行节点
     */
    private void parseNode(XWPFDocument wordDoc, XWPFParagraph currentPara, XWPFRun run, Node node) throws Exception {
        // 处理【纯文本】
        if (node instanceof TextNode) {
            String text = ((TextNode) node).text().trim();
            if (StringUtils.isNotBlank(text)) {
                run.setText(text, 0); // 第二个参数0表示追加文本（修复重复文本问题）
            }
        }

        // 处理【元素节点】
        if (node instanceof Element) {
            Element ele = (Element) node;
            String tagName = ele.tagName().toLowerCase();

            // 处理换行标签
            if ("br".equals(tagName)) {
                run.addBreak();
                return;
            }

            // 处理img图片标签（调用专门的处理方法）
            if ("img".equals(tagName)) {
                handleImageNode(wordDoc, ele, currentPara, run);
                return;
            }

            // 解析当前元素的行内样式
            parseInlineStyle(run, ele);

            // 递归解析子节点
            for (Node child : ele.childNodes()) {
                parseNode(wordDoc, currentPara, run, child);
            }
        }
    }

    /**
     * 下载网络图片并插入到Word的当前段落中（默认尺寸）
     */
    private void insertNetImageToRun(XWPFRun run, String imgUrl) throws Exception {
        insertNetImageToRun(run, imgUrl, 300, 200);
    }

    /**
     * 下载网络图片并插入到Word的当前段落中（指定尺寸）
     * @param run Word运行对象
     * @param imgUrl 图片URL
     * @param width 宽度(px)
     * @param height 高度(px)
     */
    private void insertNetImageToRun(XWPFRun run, String imgUrl, int width, int height) throws Exception {
        // 修复：正确拆分 URL，只编码路径部分，不破坏协议/域名/端口
        URL url = new URL(imgUrl);
        String protocol = url.getProtocol();
        String host = url.getHost();
        int port = url.getPort();
        String path = url.getPath();
//        String encodedPath = annotationFileComponent.getSignedUrlFromMinioPath(path);

        // 只对路径做UTF-8编码，并处理空格为%20
        String encodedPath = URLEncoder.encode(path, StandardCharsets.UTF_8.name())
                .replace("%2F", "/")  // 还原路径分隔符
                .replace("+", "%20"); // 空格标准编码

        // 拼接完整合法URL
        String encodedUrl;
        if (port == -1) {
            encodedUrl = protocol + "://" + host + encodedPath;
        } else {
            encodedUrl = protocol + "://" + host + ":" + port + encodedPath;
        }

        // 以下代码完全保持你原来的不变
        URL realUrl = new URL(encodedUrl);
        HttpURLConnection conn = (HttpURLConnection) realUrl.openConnection();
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


    /**
     * 适配接口层的HTML转Word方法，返回Word文档的字节数组（不再写入本地文件）
     * @param html 正文HTML内容
     * @param fileName Word文档标题（文件名）
     * @param columnOrnamentUrl 栏花图片URL
     * @return Word文档的字节数组，供接口返回给前端下载
     * @throws Exception 抛出异常，让接口层统一处理
     */
    public byte[] createWordForHtml(String html, String fileName, String columnOrnamentUrl) throws Exception {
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
                lanhuaRun.setText("封面图：");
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
            titleRun.setText(fileName);
            // 设置标题段落间距
            titlePara.setSpacingAfter(20 * 20); // 20pt对应20*20 EMU

            // 2.3 处理正文（修复换行问题，使用方正仿宋_GBK 三号字体，图片居中适配）
            Document jsoupDoc = Jsoup.parse(html);
            parseNodesToDoc(wordDoc, jsoupDoc.body().childNodes());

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

}