package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.StringUtils;
import org.springframework.aop.framework.AopContext;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.xcsc.FolderRoleEnum;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

import static com.atcdi.common.utils.SecurityUtils.getUsername;
import static com.atcdi.framework.datasource.DynamicDataSourceContextHolder.log;
import static com.atcdi.xcsc.FolderRoleEnum.*;

/**
 * 文件Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FilePathMappingServiceImpl implements IFilePathMappingService {
    @Autowired
    private FilePathMappingMapper filePathMappingMapper;
    @Autowired
    private AnnotationFileComponent annotationFileComponent;
    @Resource
    private IFolderPathService folderPathService;
    @Resource
    private FolderPathMapper folderPathMapper;

    private static boolean isEmpty(String str) {
        return str == null || str.trim().isEmpty();
    }

    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    @Override
    public FilePathMapping selectFilePathMappingById(Long id) {
        return filePathMappingMapper.selectFilePathMappingById(id);
    }

    @Override
    public List<String> selectMinioPathMappingByIds(Long[] ids) {
        return filePathMappingMapper.selectMinioPathMappingByIds(ids);
    }

    /*
     * 根据文件夹id查询文件列表
     *  @param folderId 文件夹id
     */
    @Override
    public List<FilePathMapping> selectFilePathMappingListByFolderId(String folderId) {
        if (folderPathService.hasFolderAccess(folderId, SecurityUtils.getLoginUser().getUser())) {
            return filePathMappingMapper.selectFilePathMappingListByFolderId(folderId);
        } else {
            log.warn("用户[{}]无文件夹[{}]的查看权限", getUsername(), folderId);
            return new ArrayList<>();
        }
    }

    /**
     * 查询文件列表
     *
     * @param filePathMapping 文件
     * @return 文件
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping filePathMapping) {
        // 0. 多关键词：将keyWords拆分为keyWordsList，供Mapper动态SQL使用
        //标签关键词表
        if (filePathMapping != null && !isEmpty(filePathMapping.getKeyWords())) {

            List<String> keyWordsList = Arrays.stream(filePathMapping.getKeyWords().split("[,\\s]+"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .collect(Collectors.toList());

            if (!keyWordsList.isEmpty()) {
                filePathMapping.setKeyWordsList(keyWordsList);
            }

        }

        //文件名关键词表
        if (filePathMapping != null && !isEmpty(filePathMapping.getFileName())) {

            List<String> fileNamekeyWordsList = Arrays.stream(filePathMapping.getFileName().split("[,\\s]+"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .collect(Collectors.toList());

            if (!fileNamekeyWordsList.isEmpty()) {
                filePathMapping.setFileNamekeyWordsList(fileNamekeyWordsList);
            }

        }

        // 1. 获取用户权限文件夹BizId列表（已包含自身公司+共享文件夹）
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        // 2. 非空则设置到参数中，传给Mapper做动态过滤（null=查全量，不设置）
        if (!CollectionUtils.isEmpty(authFolderBizIds)) {
            filePathMapping.setAuthFolderBizIds(authFolderBizIds);
        }

        // 3.  调用Mapper查询
        List<FilePathMapping> filePathMappingList = filePathMappingMapper.selectFilePathMappingList(filePathMapping);
        return filePathMappingList;
    }

    @Override
    public long countFilePathMapping(FilePathMapping filePathMapping) {
        // 同 /file/list 的权限过滤逻辑
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        if (!CollectionUtils.isEmpty(authFolderBizIds)) {
            filePathMapping.setAuthFolderBizIds(authFolderBizIds);
        }
        return filePathMappingMapper.countFilePathMapping(filePathMapping);
    }

    @Override
    public long countFilePathMappingByDeptId(Long deptId) {
        if (deptId == null || deptId <= 0) {
            return 0L;
        }
        // 复用 /file/list 的可见权限
//        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        return filePathMappingMapper.countFilePathMappingByDeptId(deptId,null);
    }

    @Override
    public List<FilePathMapping> selectFileListByFileIds(FilePathMapping filePathMapping, List<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return List.of();
        }
        // 获取用户有权限的文件夹BizId列表（已包含自身公司+共享文件夹）
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        // 调用Mapper查询
        return filePathMappingMapper.selectFileListByFileIds(filePathMapping, fileIds, authFolderBizIds);
    }

    /*
     * 查询首页素材文件列表(首页展示）（去掉天数和个数限制）
     */
    public Map<LocalDate, List<FilePathMapping>> selectIndexFileMap(int days, int limitPerDay,SysUser user) {
        // 1. 最近N天时间条件
        LocalDateTime startTimeLdt = LocalDate.now().minusDays(days - 1).atStartOfDay();
        Date startDate = Date.from(startTimeLdt.atZone(ZoneId.systemDefault()).toInstant());

        // 2. 调用公共方法获取权限文件夹BizId列表（已包含自身公司+共享文件夹）
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        List<FilePathMapping> fileList = new ArrayList<>();

        if (CollectionUtils.isEmpty(authFolderBizIds)) {
            // 情况1：超级管理员/STUDIO（authFolderBizIds=null）→ 查全量
            if (authFolderBizIds == null) {
                fileList = filePathMappingMapper.selectIndexFileList(null, startDate);
            }
            // 情况2：普通用户无权限（authFolderBizIds=空列表）→ 直接返回空，无需查询
            else {
                log.warn("普通用户[{}]无文件查询权限，直接返回空列表", getUsername());
                return new LinkedHashMap<>();
            }
        } else {
            // 情况3：普通用户有权限→查对应文件夹下的文件（原有逻辑）
            fileList = filePathMappingMapper.selectIndexFileByFolderIds(authFolderBizIds);
        }

        // 3. 日期分组+每日数量限制
        if (CollectionUtils.isEmpty(fileList)) {
            return new LinkedHashMap<>();
        }
        return fileList.stream()
                .filter(file -> file.getCreateTime() != null)
                .collect(Collectors.groupingBy(
                        file -> file.getCreateTime().toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
                        LinkedHashMap::new,
                        Collectors.collectingAndThen(
                                Collectors.toList(),
                                dailyFiles -> dailyFiles.stream().limit(limitPerDay).collect(Collectors.toList())
                        )
                ));
    }

    /**
     * 批量标注素材文件并使state=1
     * @param filePathMapping
     * @return
     */
    @Override
    public List<FilePathMapping> BatchAiAnnotationByFilePathMapping(FilePathMapping filePathMapping){
        List<FilePathMapping> filePathMappingList = filePathMappingMapper.selectFilePathMappingList(filePathMapping);

        // 按文件逐条调用AI并落库：即使中途被打断，已处理的记录也会已提交
        for (FilePathMapping item : filePathMappingList) {
            if (item == null) {
                continue;
            }

            // 仅处理图片/视频格式，其它格式直接跳过
            String filePath = item.getLocalPath();
            if (filePath == null || filePath.trim().isEmpty()) {
                filePath = item.getMinioPath();
            }
            if (filePath == null || filePath.trim().isEmpty()) {
                filePath = item.getFileName();
            }
            String ext = null;
            if (filePath != null) {
                int dotIdx = filePath.lastIndexOf('.');
                if (dotIdx >= 0 && dotIdx < filePath.length() - 1) {
                    ext = filePath.substring(dotIdx + 1).trim().toLowerCase();
                }
            }
            if (ext == null || !("jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "gif".equals(ext)
                    || "mp4".equals(ext) || "mov".equals(ext) || "avi".equals(ext) || "mkv".equals(ext)
                    || "flv".equals(ext) || "m4v".equals(ext))) {
                log.warn("id={}类型为{},跳过标注", item.getId(),ext);
                continue;
            }

            // 单条调用ai接口 进行标注
            Map<String, String> value = annotationFileComponent.requestAiCommon(item);
            if (value == null) {
                continue;
            }

            // 如果 AI 调用失败：标记为失败状态并落库
            if (value.containsKey("error")) {
                log.warn("AI 标注失败，id={}, error={}", item.getId(), value.get("error"));
                // 设置失败状态并更新数据库
                FilePathMapping failedMapping = new FilePathMapping();
                failedMapping.setId(item.getId());
                failedMapping.setAnnotationStatus("3");
                failedMapping.setUpdateBy("AI");
                failedMapping.setUpdateTime(new Date());
                this.updateOneRecordInNewTransaction(failedMapping);
                continue;
            }

            String annotation = value.get("annotationAiResult");
            String facelist = value.get("faceAiResult");
            String locationInfo = value.get("locationInfo");
            String personNames = value.get("personNames");
            String eventInfo = value.get("eventInfo");
            String relatedThemes = value.get("relatedThemes");

            FilePathMapping mapping = new FilePathMapping();
            mapping.setId(item.getId());
            mapping.setAnnotationContent(annotation);
            mapping.setLocationInfo(locationInfo);

            String pn = personNames == null ? "" : personNames.trim(); // 统一处理null和空格
            String fl = facelist == null ? "" : facelist.trim();
            String finalPersonNames;
            if (isEmpty(pn) && isEmpty(fl)) {
                finalPersonNames = "";
            } else if (isEmpty(pn)) {
                finalPersonNames = fl;
            } else if (isEmpty(fl)) {
                finalPersonNames = pn;
            } else {
                finalPersonNames = pn + "," + fl;
            }
            mapping.setPersonNames(finalPersonNames);

            mapping.setEventInfo(eventInfo);
            String rt = relatedThemes == null ? "" : relatedThemes.trim();
            if ("null".equalsIgnoreCase(rt)) {
                rt = "";
            }
            mapping.setRelatedThemes(rt);

            mapping.setAnnotationStatus("1");
            mapping.setUpdateBy("AI");
            mapping.setUpdateTime(new Date());

            // 使用新事务更新单条记录
            this.updateOneRecordInNewTransaction(mapping);
        }

        return filePathMappingMapper.selectFilePathMappingList(filePathMapping);
    }

    /**
     * 新增文件
     *
     * @param filePathMapping 文件
     * @return 结果
     */
    @Override
    public int insertFilePathMapping(FilePathMapping filePathMapping) throws Exception{
        // 新增文件前校验文件夹操作权限
        String folderId = filePathMapping.getFolderId();
        if (!hasFolderOperatePermission(folderId)) {
            log.warn("用户[{}]无文件夹[{}]的新增文件权限，拒绝新增", getUsername(), folderId);
            throw new Exception("当前文件夹下，您无操作权限");
        }
        filePathMapping.setCreateTime(DateUtils.getNowDate());
        filePathMapping.setCreateBy(getUsername());
        return filePathMappingMapper.insertFilePathMapping(filePathMapping);
    }

    @Override
    public int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList) throws Exception{
        // 批量新增前校验文件夹操作权限
        if (CollectionUtils.isEmpty(filePathMappingList)) {
            return 0; // 空列表正常返回0，无业务问题
        }
        // 所有文件必须属于同一个文件夹（业务约定），取第一个文件的folderId校验
        String folderId = filePathMappingList.get(0).getFolderId();
        if (!hasFolderOperatePermission(folderId)) {
            String username = getUsername();
            log.warn("用户[{}]无文件夹[{}]的批量新增文件权限，拒绝执行批量新增操作", username, folderId);
            throw new Exception("当前文件夹下，您无操作权限");
        }
        // 统一设置创建人
        for (FilePathMapping filePathMapping : filePathMappingList) {
            filePathMapping.setCreateBy(getUsername());
        }
        // 执行批量插入，返回实际插入条数
        return filePathMappingMapper.insertBatchFilePathMapping(filePathMappingList);
    }

    /**
     * 修改文件
     *
     * @param filePathMapping 文件
     * @return 结果
     */
//    @Override
//    public int updateFilePathMappingWithoutPremission(FilePathMapping filePathMapping) throws Exception{
//        // 修改文件前校验操作权限
//        if (!hasFileOperatePermission(filePathMapping.getId())) {
//            log.warn("用户[{}]无文件[{}]的修改权限，拒绝修改", getUsername(), filePathMapping.getId());
//            throw new Exception("当前文件夹下，您无操作权限");
//        }
//        filePathMapping.setUpdateTime(DateUtils.getNowDate());
////        filePathMapping.setUpdateBy(getUsername());
//        return filePathMappingMapper.updateFilePathMapping(filePathMapping);
//    }

    /**
     * 修改文件无权限版
     *
     * @param filePathMapping 文件
     * @return 结果
     */
    @Override
    public int updateFilePathMapping(FilePathMapping filePathMapping) throws Exception{
        // 修改文件前校验操作权限
        if (!hasFileOperatePermission(filePathMapping.getId())) {
            log.warn("用户[{}]无文件[{}]的修改权限，拒绝修改", getUsername(), filePathMapping.getId());
            throw new Exception("当前文件夹下，您无操作权限");
        }
        filePathMapping.setUpdateTime(DateUtils.getNowDate());
//        filePathMapping.setUpdateBy(getUsername());
        return filePathMappingMapper.updateFilePathMapping(filePathMapping);
    }

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingByIds(Long[] ids) throws Exception{
        // 批量删除前校验操作权限
        if (ids == null || ids.length == 0) {
            return 0;
        }
        boolean hasNoOperatePerm = Arrays.stream(ids)
                .anyMatch(id -> !hasFileOperatePermission(id));
        if (hasNoOperatePerm) {
            log.warn("用户[{}]无部分文件的删除权限，拒绝批量删除", getUsername());
            throw new Exception("当前文件夹下，您无操作权限");
        }
        return filePathMappingMapper.deleteFilePathMappingByIds(ids);
    }

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingById(Long id){
        // 单条删除前校验操作权限
        if (!hasFileOperatePermission(id)) {
            log.warn("用户[{}]无文件[{}]的删除权限，拒绝删除", getUsername(), id);
//            throw new Exception("当前文件夹下，您无操作权限");
            return 0;
        }
        return filePathMappingMapper.deleteFilePathMappingById(id);
    }

    @Override
    public List<FilePathMapping> selectFilePathMappingByIds(Long[] idList) {
        return filePathMappingMapper.selectFilePathMappingByIds(idList);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateOneRecordInNewTransaction(FilePathMapping mapping) {
        filePathMappingMapper.updateFilePathMapping(mapping);
    }

    // 核心权限方法
    /**
     * 获取当前登录用户有权限的文件夹BizId列表（**改造后**）
     * 权限规则：
     * 1. 超级管理员/STUDIO → 返回null（查全量）
     * 2. 普通用户 → 自身公司的文件夹 + 所有共享文件夹（is_shared=1）→ 实现共享查看
     * @return 有权限的文件夹BizId列表（null=查全量，空列表=无权限）
     */
    private List<String> getUserAuthFolderBizIds() {
        try {
            // 1. 获取当前登录用户
            LoginUser loginUser = SecurityUtils.getLoginUser();
            SysUser user = loginUser.getUser();
            if (user == null) {
                log.warn("获取登录用户信息失败，无文件查询权限");
                return new ArrayList<>();
            }

            // 2. 角色判断
            FolderRoleEnum roleEnum = getUserFolderRole(user);
            // 超级管理员/STUDIO：返回null，标识查全量文件，不做权限过滤
            if (roleEnum == FolderRoleEnum.SUPER_ADMIN || roleEnum == FolderRoleEnum.STUDIO) {
                return null;
            }

            // 3. 普通用户：获取「自身公司文件夹」+「所有共享文件夹」的BizId列表
            Long userDeptId = user.getDeptId();
            if (userDeptId == null || userDeptId <= 0) {
                log.warn("普通用户[{}]部门ID无效，无文件查询权限，deptId：{}", user.getUserName(), userDeptId);
                return new ArrayList<>();
            }
            // 3.1 获取自身公司的文件夹BizId
            List<String> ownCompanyFolderBizIds = folderPathMapper.selectFolderBizIdListByCompanyId(userDeptId);
            // 3.2 获取所有共享文件夹的BizId（is_shared=1）
            List<FolderPath> sharedFolders = folderPathMapper.selectSharedFolders(1);
            List<String> sharedFolderBizIds = sharedFolders.stream()
                    .map(FolderPath::getBizId)
                    .collect(Collectors.toList());

            // 3.3 合并两个列表并去重（避免自身公司的文件夹同时是共享文件夹）
            List<String> authFolderBizIds = new ArrayList<>();
            if (CollectionUtils.isNotEmpty(ownCompanyFolderBizIds)) {
                authFolderBizIds.addAll(ownCompanyFolderBizIds);
            }
            if (CollectionUtils.isNotEmpty(sharedFolderBizIds)) {
                authFolderBizIds.addAll(sharedFolderBizIds);
            }
            // 去重
            authFolderBizIds = new ArrayList<>(new LinkedHashSet<>(authFolderBizIds));

            if (CollectionUtils.isEmpty(authFolderBizIds)) {
                log.warn("普通用户[{}]无归属的文件夹+无共享文件夹，无文件查询权限，deptId：{}", user.getUserName(), userDeptId);
                return new ArrayList<>();
            }
            return authFolderBizIds;
        } catch (Exception e) {
            log.error("获取用户文件权限文件夹列表失败", e);
            return new ArrayList<>();
        }
    }

    /**
     * 新增：判断用户对**指定文件夹**是否有操作权限（修改/删除/标注/新增）
     * 操作权限规则：
     * 1. 超级管理员/STUDIO → 有
     * 2. 文件夹是共享/非共享 → 仅**文件夹所属公司的用户**有
     * @param folderId 文件夹bizId
     * @return true=有操作权限，false=无
     */
    private boolean hasFolderOperatePermission(String folderId) {
        try {
            // 空文件夹ID直接无权限
            if (isEmpty(folderId)) {
                return false;
            }
            // 超级管理员/STUDIO 拥有所有操作权限
            LoginUser loginUser = SecurityUtils.getLoginUser();
            SysUser user = loginUser.getUser();
            FolderRoleEnum roleEnum = getUserFolderRole(user);
            if (roleEnum == FolderRoleEnum.SUPER_ADMIN || roleEnum == FolderRoleEnum.STUDIO) {
                return true;
            }
            // 获取文件夹详情（包含is_shared、company_id）
            FolderPath folderPath = folderPathMapper.selectFolderPathByBizId(folderId);
            if (folderPath == null) {
                log.warn("文件夹[{}]不存在，无操作权限", folderId);
                return false;
            }
            // 核心判断：用户所属公司ID == 文件夹所属公司ID → 有操作权限
            Long userDeptId = user.getDeptId();
            Long folderCompanyId = folderPath.getCompanyId();
            return userDeptId != null && folderCompanyId != null && userDeptId.equals(folderCompanyId);
        } catch (Exception e) {
            log.error("判断文件夹[{}]操作权限失败", folderId, e);
            return false;
        }
    }

    /**
     * 新增：判断用户对**指定文件**是否有操作权限（修改/删除/标注）
     * 核心逻辑：通过文件ID查所属文件夹，再调用文件夹操作权限判断方法
     * @param fileId 文件主键ID
     * @return true=有操作权限，false=无
     */
    private boolean hasFileOperatePermission(Long fileId) {
        try {
            // 空文件ID直接无权限
            if (fileId == null || fileId <= 0) {
                return false;
            }
            // 查询文件详情，获取所属folderId
            FilePathMapping file = filePathMappingMapper.selectFilePathMappingById(fileId);
            if (file == null || isEmpty(file.getFolderId())) {
                log.warn("文件[{}]不存在/无所属文件夹，无操作权限", fileId);
                return false;
            }
            // 复用文件夹操作权限判断
            return hasFolderOperatePermission(file.getFolderId());
        } catch (Exception e) {
            log.error("判断文件[{}]操作权限失败", fileId, e);
            return false;
        }
    }

    /**
     * 原有方法：获取用户的文件夹角色（需确保该方法已实现，原有代码中未贴出，此处保留占位）
     * 注：原有代码中调用了该方法，需确保其正常返回 FolderRoleEnum
     */
    private FolderRoleEnum getUserFolderRole(SysUser user) {
        if (user.isAdmin()) {
            return FolderRoleEnum.SUPER_ADMIN;
        }
        String roleKey = user.getRoles().get(0).getRoleKey();
        if (user.getRoles().stream().anyMatch(role -> "studio".equals(role.getRoleKey()))) {
//        if (user.getRoles().get(0).getRoleKey().equals("STUDIO")) {
            return FolderRoleEnum.STUDIO;
        }
        return FolderRoleEnum.SUB_COMPANY; // 普通用户（子公司
    }

    /**
     * 统计近 30 天每日新增素材数量
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 日期 - 数量映射
     */
    @Override
    public Map<LocalDate, Long> countDailyIncreaseRecent30Days(LocalDate startDate, LocalDate endDate) {
        Map<LocalDate, Long> dailyIncreaseMap = new LinkedHashMap<>();
        
        // 遍历每一天，查询当天的新增数量
        LocalDate currentDate = startDate;
        while (!currentDate.isAfter(endDate)) {
            LocalDateTime startDateTime = currentDate.atStartOfDay();
            LocalDateTime endDateTime = currentDate.plusDays(1).atStartOfDay();
            
            Date start = Date.from(startDateTime.atZone(ZoneId.systemDefault()).toInstant());
            Date end = Date.from(endDateTime.atZone(ZoneId.systemDefault()).toInstant());
            
            long count = filePathMappingMapper.countDailyIncrease(start, end);
            dailyIncreaseMap.put(currentDate, count);
            
            currentDate = currentDate.plusDays(1);
        }
        
        return dailyIncreaseMap;
    }

    /**
     * 统计各类型素材数量
     * @return 类型 - 数量映射
     */
    @Override
    public Map<String, Long> countMaterialByType() {
        return filePathMappingMapper.countMaterialByType();
    }

    /**
     * 统计 AI 标注状态分布
     * @return 状态 - 数量映射
     */
    @Override
    public Map<String, Long> countMaterialByAnnotationStatus() {
        return filePathMappingMapper.countMaterialByAnnotationStatus();
    }

    /**
     * 统计本月新增素材数量
     * @return 本月新增素材总数
     */
    @Override
    public long countMaterialIncreaseCurrentMonth() {
        // 获取本月开始日期（当月 1 号 00:00:00）
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay().toLocalDate();
        // 获取本月结束日期（当前日期）
        LocalDate endOfMonth = LocalDate.now();
        
        Date start = Date.from(startOfMonth.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(endOfMonth.plusDays(1).atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        
        return filePathMappingMapper.countMaterialIncreaseCurrentMonth(start, end);
    }

    /**
     * 统计本月素材上传量前十名（按创建人分组）
     */
    @Override
    public List<Map<String, Object>> countTop10MaterialUploadsByUser() {
        // 获取本月开始日期（当月 1 号 00:00:00）
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay().toLocalDate();
        // 获取本月结束日期（当前日期）
        LocalDate endOfMonth = LocalDate.now();
        
        Date start = Date.from(startOfMonth.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(endOfMonth.plusDays(1).atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        
        return filePathMappingMapper.countTop10MaterialUploadsByUser(start, end);
    }

    /**
     * 移动文件（将文件移动到其他文件夹下）
     */
    @Override
    public int moveFile(Long fileId, String targetFolderId) throws Exception {
        String username = SecurityUtils.getUsername();
        
        // 1. 参数校验
        if (fileId == null || fileId <= 0) {
            throw new Exception("文件 ID 不能为空");
        }
        if (StringUtils.isEmpty(targetFolderId)) {
            throw new Exception("目标文件夹 ID 不能为空");
        }
        
        // 2. 查询源文件信息
        FilePathMapping sourceFile = selectFilePathMappingById(fileId);
        if (sourceFile == null) {
            log.warn("用户 [{}] 尝试移动不存在的文件 [{}]，拒绝移动", username, fileId);
            throw new Exception("源文件不存在");
        }
        
        // 3. 校验源文件操作权限
        if (!hasFileOperatePermission(fileId)) {
            log.warn("用户 [{}] 无源文件 [{}] 的移动权限，拒绝移动", username, fileId);
            throw new Exception("您无源文件的操作权限");
        }
        
        // 4. 校验目标文件夹操作权限（要在目标位置有新增权限）
        if (!hasFolderOperatePermission(targetFolderId)) {
            log.warn("用户 [{}] 无目标文件夹 [{}] 的接收权限，拒绝移动", username, targetFolderId);
            throw new Exception("您无目标文件夹的操作权限");
        }
        
        // 5. 检查目标文件夹是否为共享文件夹（isShared=1）
        FolderPath targetFolder = folderPathService.selectFolderPathByBizId(targetFolderId);
        if (targetFolder != null && targetFolder.getIsShared() != null && targetFolder.getIsShared() == 1) {
            log.warn("用户 [{}] 尝试将文件移动到共享文件夹 [{}]，禁止该操作", username, targetFolderId);
            throw new Exception("不能将文件移动到共享文件夹");
        }
        
        // 6. 执行移动操作（更新 folderId）
        FilePathMapping updateFile = new FilePathMapping();
        updateFile.setId(fileId);
        updateFile.setFolderId(targetFolderId);
        updateFile.setUpdateTime(DateUtils.getNowDate());
        updateFile.setUpdateBy(username);
        
        return filePathMappingMapper.updateFilePathMapping(updateFile);
    }
}