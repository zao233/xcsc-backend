package com.atcdi.xcsc.service.impl;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.xcsc.FolderRoleEnum;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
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
            return new ArrayList<>(); //todo 返回错误前端处理
        }
    }

    /**
     * 查询文件列表 （todo 未作权限控制）
     *
     * @param filePathMapping 文件
     * @return 文件
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping filePathMapping) {
        // 1. 获取用户权限文件夹BizId列表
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
    public List<FilePathMapping> selectFileListByFileIds(FilePathMapping filePathMapping, List<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return List.of();
        }
        // 复用你原有核心权限逻辑：获取用户有权限的文件夹BizId列表
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        // 调用Mapper查询（后续给Mapper加这个方法）
        return filePathMappingMapper.selectFileListByFileIds(filePathMapping, fileIds, authFolderBizIds);
    }

    /*
     * 查询最近 N 天素材文件列表(首页展示）
     */
    public Map<LocalDate, List<FilePathMapping>> selectIndexFileMap(int days, int limitPerDay, SysUser user) {
        // 1. 最近N天时间条件（原有逻辑，完全保留）
        LocalDateTime startTimeLdt = LocalDate.now().minusDays(days - 1).atStartOfDay();
        Date startDate = Date.from(startTimeLdt.atZone(ZoneId.systemDefault()).toInstant());

        // 2. 调用公共方法获取权限文件夹BizId列表
        List<String> authFolderBizIds = getUserAuthFolderBizIds();
        List<FilePathMapping> fileList = new ArrayList<>();

        if (CollectionUtils.isEmpty(authFolderBizIds)) {
            // 情况1：超级管理员/STUDIO（authFolderBizIds=null）→ 查全量
            if (authFolderBizIds == null) {
                fileList = filePathMappingMapper.selectIndexFileList(null, startDate);
            }
            // 情况2：普通用户无权限（authFolderBizIds=空列表）→ 直接返回空，无需查询
            else {
                log.warn("普通用户无文件查询权限，直接返回空列表");
                return new LinkedHashMap<>();
            }
        } else {
            // 情况3：普通用户有权限→查对应文件夹下的文件（原有逻辑）
            fileList = filePathMappingMapper.selectIndexFileByFolderIds(authFolderBizIds);
        }

        // 3. 日期分组+每日数量限制（原有逻辑，完全保留）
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
        // 调用ai接口 进行标注
        Map<Long, Map<String, String>> map = annotationFileComponent.requestAiCommon(filePathMappingList);
        // 逐条更新，每次更新都用一个新的、独立的小事务
        for (Map.Entry<Long, Map<String, String>> entry : map.entrySet()) {
            Long key = entry.getKey();    // 获取键
            Map<String, String> value = entry.getValue();  // 获取值
            System.out.println(value);
            String annotation = value.get("annotationAiResult");
            String facelist = value.get("faceAiResult");
            String locationInfo = value.get("locationInfo");
            String personNames = value.get("personNames");
            String eventInfo = value.get("eventInfo");
            String relatedThemes = value.get("relatedThemes");
            FilePathMapping mapping = new FilePathMapping();
            mapping.setId(key);
            mapping.setAnnotationContent(annotation);

            mapping.setLocationInfo(locationInfo);
            mapping.setPersonNames(facelist);
            System.out.println("personNames"+personNames+"facelist"+facelist);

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
            System.out.println("finalPersonNames："+finalPersonNames);
            mapping.setPersonNames(finalPersonNames);
//            if(personNames!="" && facelist!="") {
//                mapping.setPersonNames(personNames + "," + facelist);
//            }
//            else{
//                mapping.setPersonNames(facelist);
//            }
            mapping.setEventInfo(eventInfo);
            String rt = relatedThemes == null ? "" : relatedThemes.trim();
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
    public int insertFilePathMapping(FilePathMapping filePathMapping) {
        filePathMapping.setCreateTime(DateUtils.getNowDate());
        filePathMapping.setCreateBy(getUsername());
        return filePathMappingMapper.insertFilePathMapping(filePathMapping);
    }

    @Override
    public int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList) {
        for (FilePathMapping filePathMapping : filePathMappingList) {
            filePathMapping.setCreateBy(getUsername());
        }
        return filePathMappingMapper.insertBatchFilePathMapping(filePathMappingList);
    }

    /**
     * 修改文件
     *
     * @param filePathMapping 文件
     * @return 结果
     */
    @Override
    public int updateFilePathMapping(FilePathMapping filePathMapping) {
        filePathMapping.setUpdateTime(DateUtils.getNowDate());
        filePathMapping.setUpdateBy(getUsername());
        return filePathMappingMapper.updateFilePathMapping(filePathMapping);
    }

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingByIds(Long[] ids) {
        return filePathMappingMapper.deleteFilePathMappingByIds(ids);
    }

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingById(Long id) {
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



    // ========== 公共权限方法：获取用户有权限的文件夹BizId列表 ==========
    /**
     * 获取当前登录用户有权限的文件夹BizId列表
     * 权限规则和首页查询完全一致：超级管理员/STUDIO返回null（查全量），普通用户返回部门对应的文件夹BizId列表
     * @return 有权限的文件夹BizId列表（null=查全量，空列表=无权限）
     */
    private List<String> getUserAuthFolderBizIds() {
        try {
            // 1. 获取当前登录用户（项目通用方式，和你登录校验逻辑一致，若有工具类可替换）
            LoginUser loginUser = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            SysUser user = loginUser.getUser();
            if (user == null) {
                log.warn("获取登录用户信息失败，无文件查询权限");
                return new ArrayList<>();
            }

            // 2. 角色判断（和selectIndexFileMap完全一致的权限规则，统一维护）
            FolderRoleEnum roleEnum = getUserFolderRole(user);
            // 超级管理员/STUDIO：返回null，标识查全量文件，不做权限过滤
            if (roleEnum == FolderRoleEnum.SUPER_ADMIN || roleEnum == FolderRoleEnum.STUDIO) {
                return null;
            }

            // 3. 普通用户：根据部门ID查权限文件夹BizId列表（复用原有逻辑）
            Long userDeptId = user.getDeptId();
            if (userDeptId == null || userDeptId <= 0) {
                log.warn("普通用户[{}]部门ID无效，无文件查询权限，deptId：{}", user.getUserName(), userDeptId);
                return new ArrayList<>();
            }
            List<String> authFolderBizIds = folderPathMapper.selectFolderBizIdListByCompanyId(userDeptId);
            if (CollectionUtils.isEmpty(authFolderBizIds)) {
                log.warn("普通用户[{}]无归属的文件夹，无文件查询权限，deptId：{}", user.getUserName(), userDeptId);
                return new ArrayList<>();
            }
            return authFolderBizIds;
        } catch (Exception e) {
            log.error("获取用户文件权限文件夹列表失败", e);
            return new ArrayList<>();
        }
    }

}
