package com.atcdi.xcsc.controller;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.file.UploadFileValidateUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.service.ISysFileService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.xcsc.domain.Article;
import com.atcdi.xcsc.service.IArticleService;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.common.core.page.TableDataInfo;
import org.springframework.web.multipart.MultipartFile;

import com.atcdi.xcsc.util.Html2WordUtil;

/**
 * 稿件Controller
 *
 * @author atcdi
 * @date 2025-12-30
 */
@RestController
@RequestMapping("/article")
public class ArticleController extends BaseController
{
    @Autowired
    private IArticleService articleService;

    @Autowired
    private ISysFileService sysFileService;

    @Autowired
    private IFilePathMappingService filePathMappingService;

    @Autowired
    private FilePathMappingMapper filePathMappingMapper;
    @Autowired
    private Html2WordUtil html2WordUtil;

    private String bucketName = "article-image";


    /**
     * 上传文章插图
     */
    @PostMapping(value = "/uploadImage",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleFileUpload(
            @RequestParam(value = "file", required = true) MultipartFile file,
            @RequestHeader(value = "Authorization", required = false) String token) throws IOException {

        System.out.println("Received file: " + file.getOriginalFilename());
        Map<String, Object> result = new HashMap<>();
//        final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10M

        // 1. 校验：是否上传文件
        if (file.isEmpty()) {
            result.put("errno", 1);
            result.put("message", "请选择要上传的图片文件");
            return ResponseEntity.ok(result);
        }

        // 2. 校验：文件名是否有效
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.trim().isEmpty()) {
            result.put("errno", 1);
            result.put("message", "文件名称无效");
            return ResponseEntity.ok(result);
        }

        // 3. 校验：文件类型是否为图片（后缀 + Content-Type 双校验）
        if (!UploadFileValidateUtils.isImage(file)) {
            String contentType = file.getContentType();
            result.put("errno", 1);
            result.put("message", "文件类型错误，仅支持图片文件(jpg/jpeg/png/gif/bmp)"
                    + (contentType == null ? "" : "，当前Content-Type=" + contentType));
            return ResponseEntity.ok(result);
        }

        // 4. 校验：文件大小
//        if (file.getSize() > MAX_FILE_SIZE) {
//            result.put("errno", 1);
//            result.put("message", "图片大小超出限制，最大支持10MB");
//            return ResponseEntity.ok(result);
//        }

        try {
            // 执行文件上传，获取完整可访问URL
            String imgFullUrl = sysFileService.upload(file, "", bucketName);

            // 构造成功格式：errno=0 + data对象（包含url/alt/href）
            result.put("errno", 0); // 数字类型
            Map<String, String> data = new HashMap<>();
            data.put("url", imgFullUrl); // 必须字段（图片src）
            data.put("alt", ""); // 非必须（图片描述，默认空）
            data.put("href", ""); // 非必须（图片链接，默认空）
            result.put("data", data);

        } catch (Exception e) {
            e.printStackTrace();
            // 构造失败格式：errno≠0 + message
            result.put("errno", 1);
            result.put("message", "图片上传失败：" + e.getMessage());
        }

        return ResponseEntity.ok(result);
    }

    /**
     * HTML图文导出Word文档
     */
    @PostMapping("/exportWord")
    public ResponseEntity<byte[]> exportHtmlToWord(@RequestBody Article article) {
        try {
            String htmlContent = article.getContent();
            String filename = article.getTitle();
            String columnOrnamentUrl = article.getColumnOrnamentUrl();

            // 生成Word并获取字节数组
            byte[] wordBytes = html2WordUtil.createWordForHtml(htmlContent, filename, columnOrnamentUrl);

            // 处理文件名中文乱码
            String encodedFilename = URLEncoder.encode(filename, "UTF-8").replaceAll("\\+", "%20");

            // 构建响应头
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            headers.setContentDispositionFormData("attachment", encodedFilename + ".docx");
            headers.setContentLength(wordBytes.length);

            // 返回字节数组和响应头，触发下载
            return new ResponseEntity<>(wordBytes, headers, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            // 异常时返回错误响应
            HttpHeaders errorHeaders = new HttpHeaders();
            errorHeaders.setContentType(MediaType.APPLICATION_JSON);
            return new ResponseEntity<>("{\"msg\":\"导出失败\"}".getBytes(StandardCharsets.UTF_8), errorHeaders, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 查询我的稿件列表
     */
//    @PreAuthorize("@ss.hasPermi('system:article:list')")
    @GetMapping("/list")
    public TableDataInfo list(Article article)
    {
        startPage();
        LoginUser loginUser = getLoginUser();
        article.setCreateBy(loginUser.getUsername());
        List<Article> list = articleService.selectArticleList(article);
        return getDataTable(list);
    }
    /**
     * 查询全部稿件列表
     */
//    @PreAuthorize("@ss.hasPermi('system:article:list')")
    @GetMapping("/listAll")
    public TableDataInfo listAll(Article article)
    {
        startPage();
        List<Article> list = articleService.selectArticleList(article);
        return getDataTable(list);
    }

    /**
     * 导出稿件列表
     */
//    @PreAuthorize("@ss.hasPermi('system:article:export')")
    @Log(title = "稿件", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, Article article)
    {
        List<Article> list = articleService.selectArticleList(article);
        ExcelUtil<Article> util = new ExcelUtil<Article>(Article.class);
        util.exportExcel(response, list, "稿件数据");
    }

    /**
     * 获取稿件详细信息
     */
//    @PreAuthorize("@ss.hasPermi('system:article:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(articleService.selectArticleById(id));
    }

    /**
     * 新增稿件
     */
//    @PreAuthorize("@ss.hasPermi('system:article:add')")
    @Log(title = "稿件", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestParam(value = "file", required = false) MultipartFile file,//栏花
                          @RequestParam("title") String title,     // 文章标题
                          @RequestParam(value = "authorName", required = false) String authorName, // 作者姓名
                          @RequestParam("content") String content,//正文
                          @RequestParam(value = "attachment", required = false) MultipartFile attachment, // 附件
                          @RequestParam(value = "reviewer", required = false) String reviewer,  // 初审人（非必传）
                          @RequestParam(value = "finalReviewer", required = false) String finalReviewer, // 终审人（非必传）
                          @RequestParam(value = "auditVoucher", required = true) MultipartFile auditVoucher) throws Exception // 审核凭证（必传）
//                          @RequestParam(value = "batchImages", required = false) MultipartFile[] batchImages) // 批量图片（非必传，可多文件同名key）
    {

        LoginUser loginUser = getLoginUser();

        Article article = new Article();
        article.setTitle(title);
        article.setAuthorName(authorName);
        article.setContent(content);
        article.setReviewer(reviewer);
        article.setFinalReviewer(finalReviewer);
        // 兼容旧字段：reviewer 仍写入 approver
        article.setApprover(reviewer);
        article.setCreateBy(loginUser.getUsername());

        // 封面图：必须是图片
        if (file != null && !file.isEmpty()) {
            if (!UploadFileValidateUtils.isImage(file)) {
                String coverType = file.getContentType();
                return AjaxResult.error("封面图仅支持图片(jpg/jpeg/png/gif/bmp)" + (coverType == null ? "" : "，当前Content-Type=" + coverType));
            }
            String columnOrnamentUrl = sysFileService.upload(file, "column-ornament", "article-image");
            article.setColumnOrnamentUrl(columnOrnamentUrl);
        }

        // 附件：必须是 doc/docx（后缀 + Content-Type 双校验）
        if (attachment != null && !attachment.isEmpty()) {
            if (!UploadFileValidateUtils.isDocOrDocx(attachment)) {
                String attType = attachment.getContentType();
                return AjaxResult.error("附件仅支持doc/docx" + (attType == null ? "" : "，当前Content-Type=" + attType));
            }
            String attachmentUrl = sysFileService.upload(attachment, "attachment", "article-image");
            article.setAttachmentUrl(attachmentUrl);
        }

//        if (batchImages != null && batchImages.length > 0) {
//            for (MultipartFile batchImage : batchImages) {
//                if (batchImage != null && !batchImage.isEmpty()) {
//                    sysFileService.upload(batchImage, "batch-image", "article-image");
//                }
//            }
//        }
        // 审核凭证：必传，且必须是图片或pdf
        if (auditVoucher == null || auditVoucher.isEmpty()) {
            return AjaxResult.error("auditVoucher不能为空");
        }
        if (!UploadFileValidateUtils.isPdfOrImage(auditVoucher)) {
            String voucherType = auditVoucher.getContentType();
            return AjaxResult.error("审核凭证仅支持图片或PDF" + (voucherType == null ? "" : "，当前Content-Type=" + voucherType));
        }

        String auditVoucherUrl = sysFileService.upload(auditVoucher, "audit-voucher", "article-image");
        article.setAuditVoucherUrl(auditVoucherUrl);

        //todo
        int result = articleService.insertArticle(article);

        Long articleId = article.getId();
        FilePathMapping filePathMapping = new FilePathMapping();
        filePathMapping.setArticleId(articleId);
        filePathMapping.setArticleStatus(0);
//        filePathMappingService.updateFilePathMapping(filePathMapping);
        filePathMappingMapper.updateFilePathMapping(filePathMapping);

        return toAjax(result);
    }

    /**
     * 仅修改稿件标题和正文（轻量更新）
     */
    @Log(title = "稿件", businessType = BusinessType.UPDATE)
    @PutMapping("/content")
    public AjaxResult updateContentAndTitle(@RequestBody Article article)
    {
        if (article == null || article.getId() == null) {
            return AjaxResult.error("id不能为空");
        }
        Article update = new Article();
        update.setId(article.getId());
        update.setTitle(article.getTitle());
        update.setContent(article.getContent());
        return toAjax(articleService.updateArticle(update));
    }

    /**
     * 修改稿件
     */
//    @PreAuthorize("@ss.hasPermi('system:article:edit')")
    @Log(title = "稿件", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestParam("id") Long id,
                           @RequestParam(value = "file", required = false) MultipartFile file,
                           @RequestParam("title") String title,     // 文章标题
                           @RequestParam("authorName") String authorName, // 作者姓名
                           @RequestParam("content") String content, // 文章内容)
                           @RequestParam(value = "attachment", required = false) MultipartFile attachment,
                           @RequestParam(value = "reviewer", required = false) String reviewer,  // 初审人（非必传）
                           @RequestParam(value = "finalReviewer", required = false) String finalReviewer, // 终审人（非必传）
                           @RequestParam(value = "auditVoucher", required = true) MultipartFile auditVoucher,  // 审核凭证（必传）
                           @RequestParam(value = "batchImages", required = false) MultipartFile[] batchImages) // 批量图片（非必传，可多文件同名key）
    {
        Article article = new Article();
        article.setId(id);
        article.setTitle(title);
        article.setAuthorName(authorName);
        article.setContent(content);
        article.setReviewer(reviewer);
        article.setFinalReviewer(finalReviewer);

        // 封面图：必须是图片
        if (file != null && !file.isEmpty()) {
            if (!UploadFileValidateUtils.isImage(file)) {
                String coverType = file.getContentType();
                return AjaxResult.error("封面图仅支持图片(jpg/jpeg/png/gif/bmp)" + (coverType == null ? "" : "，当前Content-Type=" + coverType));
            }
            String columnOrnamentUrl = sysFileService.upload(file, "column-ornament", "article-image");
            article.setColumnOrnamentUrl(columnOrnamentUrl);
        }

        // 附件：必须是 doc/docx（后缀 + Content-Type 双校验）
        if (attachment != null && !attachment.isEmpty()) {
            if (!UploadFileValidateUtils.isDocOrDocx(attachment)) {
                String attType = attachment.getContentType();
                return AjaxResult.error("附件仅支持doc/docx" + (attType == null ? "" : "，当前Content-Type=" + attType));
            }
            String attachmentUrl = sysFileService.upload(attachment, "attachment", "article-image");
            article.setAttachmentUrl(attachmentUrl);
        }

        // 正文图片：必须是图片
        if (batchImages != null && batchImages.length > 0) {
            for (MultipartFile batchImage : batchImages) {
                if (batchImage != null && !batchImage.isEmpty()) {
                    if (!UploadFileValidateUtils.isImage(batchImage)) {
                        String imgType = batchImage.getContentType();
                        return AjaxResult.error("正文图片仅支持图片(jpg/jpeg/png/gif/bmp)" + (imgType == null ? "" : "，当前Content-Type=" + imgType));
                    }
                    sysFileService.upload(batchImage, "batch-image", "article-image");
                }
            }
        }

        // 必传：auditVoucher，且必须是图片或pdf
        if (auditVoucher == null || auditVoucher.isEmpty()) {
            return AjaxResult.error("auditVoucher不能为空");
        }
        if (!UploadFileValidateUtils.isPdfOrImage(auditVoucher)) {
            String voucherType = auditVoucher.getContentType();
            return AjaxResult.error("审核凭证仅支持图片或PDF" + (voucherType == null ? "" : "，当前Content-Type=" + voucherType));
        }
        String auditVoucherUrl = sysFileService.upload(auditVoucher, "audit-voucher", "article-image");
        article.setAuditVoucherUrl(auditVoucherUrl);

        return toAjax(articleService.updateArticle(article));
    }

    /**
     * 审批稿件
     */
//    @PreAuthorize("@ss.hasPermi('system:article:edit')")
    @Log(title = "稿件", businessType = BusinessType.UPDATE)
    @PutMapping("/approval")
    public AjaxResult approval(@RequestBody Article article)
    {
        if (article.getId() == null) {
            return error("稿件ID不能为空");
        }
        if (article.getApprovalStatus() == null) {
            return error("审批状态不能为空");
        }
        article.setApprover(getUsername());
        article.setApprovalTime(new Date());
        int result = articleService.approvalArticle(article);
        return toAjax(result);
    }

    /**
     * 删除稿件
     */
//    @PreAuthorize("@ss.hasPermi('system:article:remove')")
    @Log(title = "稿件", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(articleService.deleteArticleByIds(ids));
    }
}
