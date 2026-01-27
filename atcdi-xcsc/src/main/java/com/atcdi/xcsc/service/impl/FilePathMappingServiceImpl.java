package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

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

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件
     */
    @Override
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping) {
        List<FilePathMapping> filePathMappingList = filePathMappingMapper.selectFilePathMappingList(FilePathMapping);
        return filePathMappingList;
    }

    @Override
    public Map<LocalDate, List<FilePathMapping>> selectFilePathMappingMap(FilePathMapping FilePathMapping) {
        List<FilePathMapping> filePathMappingList = filePathMappingMapper.selectFilePathMappingList(FilePathMapping);
        Map<LocalDate, List<FilePathMapping>> collect = filePathMappingList.stream()
                .collect(Collectors.groupingBy(
                        mapping -> {
                            // 将 Date 转换为 LocalDate（精确到天），指定时区（避免默认时区问题）
                            return mapping.getCreateTime().toInstant()
                                    .atZone(ZoneId.systemDefault()) // 或指定具体时区，如 ZoneId.of("Asia/Shanghai")
                                    .toLocalDate();
                        }
                ));
        return collect;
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

}
