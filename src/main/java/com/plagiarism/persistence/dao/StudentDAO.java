package com.plagiarism.persistence.dao;

import com.plagiarism.domain.Student;

import java.util.List;

public interface StudentDAO {
    List<Student> findByName(String firstName, String lastName);

    Student save(Student student);
}
