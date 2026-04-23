package dev.krkhnh.patientapi;

import com.google.cloud.firestore.Firestore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class PatientApiApplicationTests {

	@MockitoBean
	Firestore firestore;

	@Test
	void contextLoads() {
	}

}
