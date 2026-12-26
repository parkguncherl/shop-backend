package com.shop.api.biz.product.service;

import com.shop.api.biz.system.service.UserService;
import com.shop.core.biz.common.dao.FileDao;
import com.shop.core.entity.FileMng;
import com.shop.core.entity.User;
import com.shop.core.enums.ApiResultCode;
import com.shop.core.enums.FilePathType;
import com.shop.core.exception.CustomRuntimeException;
import com.shop.core.product.dao.ProductMngDao;
import com.shop.core.product.vo.request.ProductMngRequest;
import com.shop.core.product.vo.response.ProductMngResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;


/**
 * <pre>
 * Description: ProductMng Service
 * Date: 2026/03/09
 * Author: park junsung
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductMngService {

    private final ProductMngDao productMngDao;
    private final FileDao fileDao;

    private final UserService userService;

    /**
     * 상품관리-상품컨텐츠목록 조회
     * @param productInfoFilter
     * @return ProductInfo List
     */
    public List<ProductMngResponse.ProductInfo> selectProdInfoList(ProductMngRequest.ProductInfoFilter productInfoFilter, User jwtUser) {
        return productMngDao.selectProdInfoList(productInfoFilter);
    }

    /**
     * 판매상품관리-상품정보 목록 조회 (협력업체 조건 제외)
     * @param productInfoFilter
     * @return ProductInfo List
     */
    public List<ProductMngResponse.ProductInfo> sellProdInfoList(ProductMngRequest.ProductInfoFilter productInfoFilter, User jwtUser) {
        return productMngDao.sellProdInfoList(productInfoFilter);
    }

    /**
     * 상품관리-상품정보 상세 조회
     * @param productDetInfoFilter
     * @return ProductDetInfo List
     */
    public List<ProductMngResponse.ProductDetInfo> selectProdDetInfo(ProductMngRequest.ProductDetInfoFilter productDetInfoFilter) {
        return productMngDao.selectProdDetInfo(productDetInfoFilter);
    }

    /**
     * 상품관리-카테고리 연결상품정보 목록 조회
     * @param categoryProductInfoFilter
     * @return CategoryProductInfo List
     */
    public List<ProductMngResponse.CategoryProductInfo> selectCategoryProductInfoList(ProductMngRequest.CategoryProductInfoFilter categoryProductInfoFilter, User jwtUser) {
        return productMngDao.selectCategoryProductInfoList(categoryProductInfoFilter);
    }

    /**
     * 상품관리-카테고리별 상품 건수 목록 조회
     * @param jwtUser
     * @return CategoryWithCount List
     */
    public List<ProductMngResponse.CategoryWithCount> selectCategoryListWithCount(User jwtUser) {
        return productMngDao.selectCategoryListWithCount(jwtUser.getId());
    }

    /**
     * 상품관리-상품정보 및 상품상세정보 추가(혹은 product 식별자(id) 가 주어질 시 상품상세정보 추가) 관련 비즈니스 동작 처리
     * @param insertProductInfo
     * @return
     */
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void insertProductInfo(ProductMngRequest.InsertProductInfo insertProductInfo, User jwtUser) {
        if (insertProductInfo.getProductDet() == null) {
            // 상품상세정보는 필수값
            throw new CustomRuntimeException("상품상세정보를 찾을 수 없음");
        }

        /** id 존재 여부에 따라 상품정보 및 상세정보 추가 혹은 상세정보 추가로 분기 */
        if (insertProductInfo.getId() == null) {
            // tb_file 인서트 영역
            FileMng fileMngForRep = new FileMng();
            fileMngForRep.setFileType(FilePathType.PRODUCT_CONTENTS.getCode());
            fileMngForRep.setCreUser(jwtUser.getLoginId());
            fileMngForRep.setUpdUser(jwtUser.getLoginId());
            Integer insertedFileInfoCntForRep = fileDao.insertFile(fileMngForRep);
            if (!insertedFileInfoCntForRep.equals(1)) {
                throw new CustomRuntimeException("상품정보에 연계되어지는 파일(이미지) 정보가 정상 추가되지 못함");
            }
            insertProductInfo.setRepFileId(fileMngForRep.getId()); // fileId 할당(for rep)

            FileMng fileMngForDetail = new FileMng();
            fileMngForDetail.setFileType(FilePathType.PRODUCT_CONTENTS.getCode());
            fileMngForDetail.setCreUser(jwtUser.getLoginId());
            fileMngForDetail.setUpdUser(jwtUser.getLoginId());
            Integer insertedFileInfoCntForDetail = fileDao.insertFile(fileMngForDetail);
            if (!insertedFileInfoCntForDetail.equals(1)) {
                throw new CustomRuntimeException("상품정보에 연계되어지는 파일(이미지) 정보가 정상 추가되지 못함");
            }
            insertProductInfo.setDetailFileId(fileMngForDetail.getId()); // fileId 할당(for detail)

            FileMng fileMngForSize = new FileMng();
            fileMngForSize.setFileType(FilePathType.PRODUCT_CONTENTS.getCode());
            fileMngForSize.setCreUser(jwtUser.getLoginId());
            fileMngForSize.setUpdUser(jwtUser.getLoginId());
            Integer insertedFileInfoCntForSize = fileDao.insertFile(fileMngForSize);
            if (!insertedFileInfoCntForSize.equals(1)) {
                throw new CustomRuntimeException("상품정보에 연계되어지는 파일(이미지) 정보가 정상 추가되지 못함");
            }
            insertProductInfo.setSizeFileId(fileMngForSize.getId()); // fileId 할당(for size)

            FileMng fileMngForEtc = new FileMng();
            fileMngForEtc.setFileType(FilePathType.PRODUCT_CONTENTS.getCode());
            fileMngForEtc.setCreUser(jwtUser.getLoginId());
            fileMngForEtc.setUpdUser(jwtUser.getLoginId());
            Integer insertedFileInfoCntForEtc = fileDao.insertFile(fileMngForEtc);
            if (!insertedFileInfoCntForEtc.equals(1)) {
                throw new CustomRuntimeException("상품정보에 연계되어지는 파일(이미지) 정보가 정상 추가되지 못함");
            }
            insertProductInfo.setEtcFileId(fileMngForEtc.getId()); // fileId 할당(for etc)

            Integer partnerId = userService.selectPartnerIdByLoginId(jwtUser.getLoginId());

            insertProductInfo.setPartnerId(partnerId);

            insertProductInfo.setCreUser(jwtUser.getLoginId());
            insertProductInfo.setUpdUser(jwtUser.getLoginId());
            Integer insertedProductCnt = productMngDao.insertProduct(insertProductInfo);

            if (insertedProductCnt != 1) {
                throw new CustomRuntimeException("상품정보를 정상적으로 추가하지 못함");
            }
        }

        ProductMngRequest.InsertProductDet baseDet = insertProductInfo.getProductDet();
        baseDet.setProductId(insertProductInfo.getId()); // prod Id 할당(요청 시점에 전달된 값 혹은 insert 시점에 할당되어진 값)
        baseDet.setCreUser(jwtUser.getLoginId());
        baseDet.setUpdUser(jwtUser.getLoginId());

        // 사이즈/컬러가 콤마(,)로 여러 개 전달되면 (사이즈 x 컬러) 조합만큼 상세를 생성한다.
        String[] sizes = splitByComma(baseDet.getProductDetSize());
        String[] colors = splitByComma(baseDet.getProductDetColor());
        int expectedCnt = sizes.length * colors.length;
        int insertedProductDetCnt = 0;
        for (String size : sizes) {
            for (String color : colors) {
                baseDet.setProductDetSize(size); // 콤바 기준 trim 된 단건 값
                baseDet.setProductDetColor(color);
                insertedProductDetCnt += productMngDao.insertProductDet(baseDet); // PRODUCT_DET_SEQ 는 GET_NEXT_PRODUCT_DET_SEQ 로 자동 증가
            }
        }

        if (insertedProductDetCnt != expectedCnt) {
            throw new CustomRuntimeException("상품상세정보를 정상적으로 추가하지 못함");
        }

        // 연결할 카테고리 목록 산출 (복수 선택 categoryIds 우선, 없으면 단건 categoryId)
        java.util.List<Integer> categoryIds = new java.util.ArrayList<>();
        if (insertProductInfo.getCategoryIds() != null && !insertProductInfo.getCategoryIds().isEmpty()) {
            categoryIds.addAll(insertProductInfo.getCategoryIds());
        } else if (insertProductInfo.getCategoryId() != null) {
            categoryIds.add(insertProductInfo.getCategoryId());
        }
        // 중복 제거 후 각 카테고리에 상품 연결
        for (Integer categoryId : categoryIds.stream().filter(java.util.Objects::nonNull).distinct().toList()) {
            ProductMngRequest.InsertCategoryProduct insertCategoryProduct = new ProductMngRequest.InsertCategoryProduct();
            insertCategoryProduct.setCategoryId(categoryId);
            insertCategoryProduct.setProductId(insertProductInfo.getId());
            insertCategoryProduct.setPartnerId(jwtUser.getId());
            insertCategoryProduct.setCreUser(jwtUser.getLoginId());
            insertCategoryProduct.setUpdUser(jwtUser.getLoginId());
            productMngDao.insertCategoryProduct(insertCategoryProduct);
        }
    }

    /**
     * 콤마(,) 구분 문자열 → trim 된 값 배열. null/빈 값은 단일 원소(원본)로 반환하여 최소 1건은 생성되도록 한다.
     */
    private String[] splitByComma(String value) {
        if (value == null) {
            return new String[]{ null };
        }
        String[] parts = java.util.Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
        return parts.length == 0 ? new String[]{ value.trim() } : parts;
    }

    /**
     * 상품관리-상품상세정보 추가 관련 비즈니스 동작 처리
     * @param insertProductDet
     * @return
     */
    public Integer insertProductDet(ProductMngRequest.InsertProductDet insertProductDet, User jwtUser) {
        if (insertProductDet.getProductId() == null) {
            throw new IllegalArgumentException("연관 상품정보 식별자를 찾을 수 없음");
        }
        insertProductDet.setCreUser(jwtUser.getLoginId());
        insertProductDet.setUpdUser(jwtUser.getLoginId());
        return productMngDao.insertProductDet(insertProductDet);
    }

    /**
     * 상품관리-상품정보 수정 관련 비즈니스 동작 처리
     * @param updateProduct
     * @return
     */
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Integer updateProduct(ProductMngRequest.UpdateProduct updateProduct, User jwtUser) {

        /** 계절 식별 영역 기본값 할당 영역 */
        if (updateProduct.getIsSpring() == null) {
            updateProduct.setIsSpring("N");
        }
        if (updateProduct.getIsSummer() == null) {
            updateProduct.setIsSummer("N");
        }
        if (updateProduct.getIsAutumn() == null) {
            updateProduct.setIsAutumn("N");
        }
        if (updateProduct.getIsWinter() == null) {
            updateProduct.setIsWinter("N");
        }

        updateProduct.setUpdUser(jwtUser.getLoginId());
        Integer updatedCnt = productMngDao.updateProduct(updateProduct);

        // 카테고리 재조정: 전달된 categoryIds 를 최종 상태로 반영한다.
        //  - categoryIds == null : 카테고리 미관리 요청으로 보고 기존 연결을 건드리지 않는다.
        //  - categoryIds == []   : 모든 연결을 해제한다.
        //  - categoryIds == [..] : 목록에 없는 연결은 소프트 삭제하고, 새 연결은 추가한다(멱등).
        if (updateProduct.getCategoryIds() != null) {
            java.util.List<Integer> desired = updateProduct.getCategoryIds().stream()
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .toList();

            // 1) 더 이상 선택되지 않은 연결 소프트 삭제 (기존에 유지되는 연결의 seq 순서는 보존)
            productMngDao.deleteCategoryProductNotIn(updateProduct.getId(), desired, jwtUser.getLoginId());

            // 2) 새로 선택된 연결 추가 (ON CONFLICT DO NOTHING 으로 중복 방지)
            for (Integer categoryId : desired) {
                ProductMngRequest.InsertCategoryProduct insertCategoryProduct = new ProductMngRequest.InsertCategoryProduct();
                insertCategoryProduct.setCategoryId(categoryId);
                insertCategoryProduct.setProductId(updateProduct.getId());
                insertCategoryProduct.setPartnerId(jwtUser.getId());
                insertCategoryProduct.setCreUser(jwtUser.getLoginId());
                insertCategoryProduct.setUpdUser(jwtUser.getLoginId());
                productMngDao.insertCategoryProduct(insertCategoryProduct);
            }
        }
        return updatedCnt;
    }

    /**
     * 상품관리-상품상세정보 수정 관련 비즈니스 동작 처리
     * @param updateProductDet
     * @return
     */
    public Integer updateProductDet(ProductMngRequest.UpdateProductDet updateProductDet, User jwtUser) {
        updateProductDet.setUpdUser(jwtUser.getLoginId());
        return productMngDao.updateProductDet(updateProductDet);
    }

    /**
     * 상품관리-상품정보 삭제 관련 비즈니스 동작 처리
     * @param deleteProduct
     * @return
     */
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Integer deleteProduct(ProductMngRequest.DeleteProduct deleteProduct, User jwtUser) {
        deleteProduct.setUpdUser(jwtUser.getLoginId());
        productMngDao.deleteCategoryProductByProductId(deleteProduct);
        return productMngDao.deleteProduct(deleteProduct);
    }

    /**
     * 상품관리-상품상세정보 삭제 관련 비즈니스 동작 처리
     * @param deleteProductDet
     * @return
     */
    public Integer deleteProductDet(ProductMngRequest.DeleteProductDet deleteProductDet, User jwtUser) {
        deleteProductDet.setUpdUser(jwtUser.getLoginId());
        return productMngDao.deleteProductDet(deleteProductDet);
    }

    /**
     * 상품관리-일부 제외된 상품정보 조회
     * @param productInfoWithExclusionFilter
     * @return ProductInfoByExclusion List
     */
    public List<ProductMngResponse.ProductInfoByExclusion> selectProdInfoListWithExclusion(ProductMngRequest.ProductInfoWithExclusionFilter productInfoWithExclusionFilter, User jwtUser) {
        return productMngDao.selectProdInfoListWithExclusion(productInfoWithExclusionFilter);
    }

    /**
     * 신규 카테고리 연결상품 데이터 추가 관련 비즈니스 로직
     * @param insertCategoryProduct
     * @return 추가된 행의 수
     */
    public Integer insertCategoryProduct(ProductMngRequest.InsertCategoryProduct insertCategoryProduct, User jwtUser) {
        insertCategoryProduct.setPartnerId(jwtUser.getId());
        insertCategoryProduct.setCreUser(jwtUser.getLoginId());
        insertCategoryProduct.setUpdUser(jwtUser.getLoginId());
        return productMngDao.insertCategoryProduct(insertCategoryProduct);
    }

    /**
     * 기존 카테고리 연결상품 데이터 수정 관련 비즈니스 로직
     * @param updateCategoryProduct
     * @return 추가된 행의 수
     */
    public Integer updateCategoryProduct(ProductMngRequest.UpdateCategoryProduct updateCategoryProduct, User jwtUser) {
        updateCategoryProduct.setUpdUser(jwtUser.getLoginId());
        return productMngDao.updateCategoryProduct(updateCategoryProduct);
    }

    /**
     * 카테고리 연결상품 데이터 삭제 관련 비즈니스 로직
     * @param deleteCategoryProduct
     * @return 추가된 행의 수
     */
    public Integer deleteCategoryProduct(ProductMngRequest.DeleteCategoryProduct deleteCategoryProduct, User jwtUser) {
        deleteCategoryProduct.setUpdUser(jwtUser.getLoginId());
        return productMngDao.deleteCategoryProduct(deleteCategoryProduct);
    }

    /**
     * 전달된 카테고리 식별자(categoryId) 에 대응하는 categoryProduct 의 seq 변환, 기존 from seq 에 대응하는 요소를 to seq 로 이동,
     * 또한 이들을 포함한 중간 요소들의 seq를 from to seq 의 대소비교 결과에 따라 +-1씩 조정
     *
     * @param updateCategoryProductSeq
     * @return
     */
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void updateCategoryProductSeq(ProductMngRequest.UpdateCategoryProductSeq updateCategoryProductSeq, User jwtUser) {
        if (updateCategoryProductSeq.getFromSeq() == null ||  updateCategoryProductSeq.getToSeq() == null || updateCategoryProductSeq.getFromSeq().equals(updateCategoryProductSeq.getToSeq())) {
            throw new IllegalArgumentException("from seq, to Seq 값 중 일부가 부재함 혹은 이들이 고유하여 요청 처리에 사용할 수 없음");
        }

        ProductMngRequest.CategoryProductInfoFilter categoryProductInfoFilter = new ProductMngRequest.CategoryProductInfoFilter();
        categoryProductInfoFilter.setCategoryId(updateCategoryProductSeq.getCategoryId());

        // 목록 조회
        List<ProductMngResponse.CategoryProductInfo> categoryProductInfoList = productMngDao.selectCategoryProductInfoList(categoryProductInfoFilter);
        List<ProductMngRequest.UpdateCategoryProduct> updateCategoryProductDtoList = new ArrayList<>();

        if (updateCategoryProductSeq.getFromSeq() < updateCategoryProductSeq.getToSeq()) {
            // 하단 행으로의 이동

            // 조회된 배열 요소 중 fromSeq 이상 toSeq 이하에 대응하는 seq 를 갖는 요소만을 필터링
            List<ProductMngResponse.CategoryProductInfo> categoryProductInfoListFromSeqToDestSeq = categoryProductInfoList.stream().filter((contentProductInfo ->
                    contentProductInfo.getSeq() >= updateCategoryProductSeq.getFromSeq() && contentProductInfo.getSeq() <= updateCategoryProductSeq.getToSeq()
            )).toList();

            updateCategoryProductDtoList = categoryProductInfoListFromSeqToDestSeq.stream().map((categoryProductInfo) -> {
                ProductMngRequest.UpdateCategoryProduct updateCategoryProductDto = new ProductMngRequest.UpdateCategoryProduct();

                if (Objects.equals(categoryProductInfo.getSeq(), updateCategoryProductSeq.getFromSeq())) {
                    // 이동하고자 하는 대상 요소에 대응하는 요소
                    updateCategoryProductDto.setId(categoryProductInfo.getCategoryProductId()); // 수정에 필요한 식별자 할당(카테고리 연결상품 id(selectCategoryProductInfoList 쿼리문 참조))
                    updateCategoryProductDto.setSeq(updateCategoryProductSeq.getToSeq()); // 이동하고자 하는 seq(to) 할당

                    return updateCategoryProductDto;
                } else {
                    // 이외에는 -1씩 조정(나머지 요소는 fromSeq 에 대응하는 요소가 이동한 공백을 채우려 한칸씩 위로 이동)
                    updateCategoryProductDto.setId(categoryProductInfo.getCategoryProductId()); // 수정에 필요한 식별자 할당(카테고리 연결상품 id(카테고리 연결상품 id(selectCategoryProductInfoList 쿼리문 참조))
                    updateCategoryProductDto.setSeq(categoryProductInfo.getSeq() - 1); // 이동하고자 하는 seq(기존 seq - 1) 할당

                    return updateCategoryProductDto;
                }
            }).toList();

            //contentsProductInfoList.subList()

        } else if (updateCategoryProductSeq.getToSeq() < updateCategoryProductSeq.getFromSeq()) {
            // 상단 행으로의 이동

            // 조회된 배열 요소 중 fromSeq 이하 toSeq 이상에 대응하는 seq 를 갖는 요소만을 필터링
            List<ProductMngResponse.CategoryProductInfo> categoryProductInfoListFromSeqToDestSeq = categoryProductInfoList.stream().filter((contentProductInfo ->
                    contentProductInfo.getSeq() >= updateCategoryProductSeq.getToSeq() && contentProductInfo.getSeq() <= updateCategoryProductSeq.getFromSeq()
            )).toList();

            updateCategoryProductDtoList = categoryProductInfoListFromSeqToDestSeq.stream().map((categoryProductInfo) -> {
                ProductMngRequest.UpdateCategoryProduct updateCategoryProductDto = new ProductMngRequest.UpdateCategoryProduct();

                if (Objects.equals(categoryProductInfo.getSeq(), updateCategoryProductSeq.getFromSeq())) {
                    // 이동하고자 하는 대상 요소에 대응하는 요소
                    updateCategoryProductDto.setId(categoryProductInfo.getCategoryProductId()); // 수정에 필요한 식별자 할당(카테고리 연결상품 id(카테고리 연결상품 id(selectCategoryProductInfoList 쿼리문 참조))
                    updateCategoryProductDto.setSeq(updateCategoryProductSeq.getToSeq()); // 이동하고자 하는 seq(to) 할당

                    return updateCategoryProductDto;
                } else {
                    // 이외에는 +1씩 조정(나머지 요소는 fromSeq 에 대응하는 요소가 이동한 공백을 채우려 한칸씩 아래로 이동)
                    updateCategoryProductDto.setId(categoryProductInfo.getCategoryProductId()); // 수정에 필요한 식별자 할당(카테고리 연결상품 id(카테고리 연결상품 id(selectCategoryProductInfoList 쿼리문 참조))
                    updateCategoryProductDto.setSeq(categoryProductInfo.getSeq() + 1); // 이동하고자 하는 seq(기존 seq + 1) 할당

                    return updateCategoryProductDto;
                }
            }).toList();
        }
        int insertedRowCnt = 0;
        for (ProductMngRequest.UpdateCategoryProduct updateCategoryProduct : updateCategoryProductDtoList) {
            updateCategoryProduct.setCreUser(jwtUser.getLoginId());
            updateCategoryProduct.setUpdUser(jwtUser.getLoginId());

            insertedRowCnt += productMngDao.updateCategoryProduct(updateCategoryProduct);
        }
        if (insertedRowCnt != updateCategoryProductDtoList.size()) {
            throw new CustomRuntimeException("순서를 수정하고자 하는 카테고리 연결상품 일부의 수정 동작이 누락 혹은 정상적으로 이루어지지 아니함");
        }
    }
}
