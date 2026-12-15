package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductTypeServiceTest {

    @Mock
    private ProductTypeRepository productTypeRepoMock;
    @Mock
    private ProductRepository productRepoMock;

    @InjectMocks
    private ProductTypeService productTypeService;

    @Test
    void deleteWithProductsThrowsAndNeverDeletes() {
        when(productTypeRepoMock.findById(1L)).thenReturn(Optional.of(new ProductType()));
        when(productRepoMock.existsByProductType_IdProductType(1L)).thenReturn(true);

        assertThrows(HasDependenciesException.class, () -> productTypeService.deleteById(1L));

        verify(productTypeRepoMock, never()).delete(any());
        verify(productTypeRepoMock, never()).deleteById(any());
    }

    @Test
    void deleteWithoutProductsDeletes() {
        ProductType type = new ProductType();
        when(productTypeRepoMock.findById(1L)).thenReturn(Optional.of(type));
        when(productRepoMock.existsByProductType_IdProductType(1L)).thenReturn(false);

        productTypeService.deleteById(1L);

        verify(productTypeRepoMock).delete(type);
    }

    @Test
    void deleteUnknownTypeThrowsNotFound() {
        when(productTypeRepoMock.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> productTypeService.deleteById(1L));

        verify(productTypeRepoMock, never()).delete(any());
    }
}
