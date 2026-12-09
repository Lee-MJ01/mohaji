package com.ssafy.bu0305.model.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.external.TourPhotoClient;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Photo;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;

class PhotoServiceImplTest {

    @Test
    void photos_deduplicatesThumbnailAndProtocolDuplicates() {
        AttractionMapper attractionMapper = mock(AttractionMapper.class);
        HotplaceMapper hotplaceMapper = mock(HotplaceMapper.class);
        TourPhotoClient tourPhotoClient = mock(TourPhotoClient.class);

        Attraction a = new Attraction();
        a.setNo(58618);
        a.setContentId(12345);
        a.setTitle("해운대");
        a.setFirstImage1("http://tong.visitkorea.or.kr/cms/resource/12/123_image2_1.jpg");
        a.setFirstImage2("http://tong.visitkorea.or.kr/cms/resource/12/123_image3_1.jpg");
        when(attractionMapper.selectByNo(58618)).thenReturn(a);
        when(tourPhotoClient.images(12345)).thenReturn(List.of(
                "https://tong.visitkorea.or.kr/cms/resource/12/123_image2_1.jpg",
                "https://tong.visitkorea.or.kr/cms/resource/12/999_image2_1.jpg"));

        PhotoServiceImpl service = new PhotoServiceImpl(attractionMapper, hotplaceMapper, tourPhotoClient);
        List<Photo> photos = service.photos(58618);

        assertThat(photos).extracting(Photo::url).containsExactly(
                "http://tong.visitkorea.or.kr/cms/resource/12/123_image2_1.jpg",
                "https://tong.visitkorea.or.kr/cms/resource/12/999_image2_1.jpg");
    }
}
