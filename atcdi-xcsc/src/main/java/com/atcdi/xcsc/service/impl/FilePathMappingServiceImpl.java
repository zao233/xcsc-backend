package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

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
    public Boolean selectFilePathMappingAnnotation() {
        List<FilePathMapping> filePathMappingList = filePathMappingMapper.selectFilePathMappingWithOutAnnotation();
        Map<Long, String> map = annotationFileComponent.requestAiCommon(filePathMappingList);
        int result = 0;
        for (Map.Entry<Long, String> entry : map.entrySet()) {
            Long key = entry.getKey();    // 获取键
            String value = entry.getValue();  // 获取值
            System.out.println(value);
            FilePathMapping mapping = new FilePathMapping();
            mapping.setId(key);
            mapping.setAnnotationContent(value);
            mapping.setAnnotationStatus("1");
            result += filePathMappingMapper.updateFilePathMapping(mapping);
        }
        return result == map.size();
    }

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    @Override
    public int insertFilePathMapping(FilePathMapping FilePathMapping) {
        FilePathMapping.setCreateTime(DateUtils.getNowDate());
        return filePathMappingMapper.insertFilePathMapping(FilePathMapping);
    }

    @Override
    public int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList) {
        return filePathMappingMapper.insertBatchFilePathMapping(filePathMappingList);
    }

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    @Override
    public int updateFilePathMapping(FilePathMapping FilePathMapping) {
        FilePathMapping.setUpdateTime(DateUtils.getNowDate());
        return filePathMappingMapper.updateFilePathMapping(FilePathMapping);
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
}
