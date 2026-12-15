package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.entity.ProductBox;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductBoxRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductBoxServiceTest {

    @Mock
    private ProductBoxRepository productBoxRepoMock;
    @Mock
    private OrderRepository orderRepoMock;

    @InjectMocks
    private ProductBoxService productBoxService;

    @Test
    void deleteBoxInAnOrderThrowsAndNeverDeletes() {
        when(productBoxRepoMock.findById(1L)).thenReturn(Optional.of(new ProductBox()));
        when(orderRepoMock.existsByProductBoxes_IdProductBox(1L)).thenReturn(true);

        assertThrows(HasDependenciesException.class, () -> productBoxService.deleteById(1L));

        verify(productBoxRepoMock, never()).delete(any());
        verify(productBoxRepoMock, never()).deleteById(any());
    }

    @Test
    void deleteBoxWithoutOrdersDeletes() {
        ProductBox box = new ProductBox();
        when(productBoxRepoMock.findById(1L)).thenReturn(Optional.of(box));
        when(orderRepoMock.existsByProductBoxes_IdProductBox(1L)).thenReturn(false);

        productBoxService.deleteById(1L);

        verify(productBoxRepoMock).delete(box);
    }

    @Test
    void deleteUnknownBoxThrowsNotFound() {
        when(productBoxRepoMock.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> productBoxService.deleteById(1L));

        verify(productBoxRepoMock, never()).delete(any());
    }
}
