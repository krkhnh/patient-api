package com.inspline.be2backend;

import com.google.cloud.firestore.Firestore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class Be2BackendApplicationTests {

	@MockitoBean
	Firestore firestore;

	@Test
	void contextLoads() {
	}

}
