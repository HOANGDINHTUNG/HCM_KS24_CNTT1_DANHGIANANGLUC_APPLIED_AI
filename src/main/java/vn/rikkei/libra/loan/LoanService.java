package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BadRequestException;
import vn.rikkei.libra.common.BusinessException;
import vn.rikkei.libra.common.ResourceNotFoundException;

@Service
@Transactional
public class LoanService {

    /** Mỗi lượt mượn được giữ sách 14 ngày. */
    public static final int LOAN_DAYS = 14;
    public static final int RENEW_DAYS = 7;
    public static final int MAX_RENEW_COUNT = 2;
    public static final long LATE_FEE_PER_DAY = 5000L;
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "OVERDUE", "RETURNED");

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;

    public LoanService(LoanRepository loanRepository, BookRepository bookRepository) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
    }

    public LoanResponse borrow(CreateLoanRequest req) {
        Book book = bookRepository.findById(req.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sách id=" + req.bookId()));
        if (book.getAvailableCopies() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_COPY_AVAILABLE", "Sách đã được mượn hết");
        }
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail(req.readerEmail().trim().toLowerCase());
        LocalDate today = LocalDate.now();
        loan.setBorrowedAt(today);
        loan.setDueDate(today.plusDays(LOAN_DAYS));
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse returnBook(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        loan.setReturnedAt(LocalDate.now());
        Book book = loan.getBook();
        book.setAvailableCopies(book.getAvailableCopies() + 1);
        return LoanResponse.from(loan);
    }

    public LoanResponse renew(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        LocalDate today = LocalDate.now();
        if (loan.getDueDate().isBefore(today)) {
            throw new BusinessException(HttpStatus.CONFLICT, "OVERDUE", "Lượt mượn đã quá hạn, không thể gia hạn");
        }
        int currentRenew = loan.getRenewCount() == null ? 0 : loan.getRenewCount();
        if (currentRenew >= MAX_RENEW_COUNT) {
            throw new BusinessException(HttpStatus.CONFLICT, "RENEW_LIMIT", "Đã đạt số lần gia hạn tối đa");
        }
        loan.setDueDate(loan.getDueDate().plusDays(RENEW_DAYS));
        loan.setRenewCount(currentRenew + 1);
        return LoanResponse.from(loan);
    }

    @Transactional(readOnly = true)
    public List<ReaderLoanResponse> getReaderLoans(String email, String status) {
        String filterStatus = normalizeStatusFilter(status);
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        LocalDate today = LocalDate.now();
        return loanRepository.findByReaderEmailIgnoreCaseWithBook(normalizedEmail).stream()
                .map(loan -> toReaderLoanResponse(loan, today))
                .filter(item -> filterStatus == null || filterStatus.equals(item.status()))
                .toList();
    }

    private String normalizeStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw new BadRequestException("status phải thuộc ACTIVE, OVERDUE hoặc RETURNED");
        }
        return normalized;
    }

    private ReaderLoanResponse toReaderLoanResponse(Loan loan, LocalDate today) {
        String status = resolveStatus(loan, today);
        long overdueDays = calculateOverdueDays(loan, status, today);
        long lateFee = overdueDays * LATE_FEE_PER_DAY;
        return new ReaderLoanResponse(
                loan.getId(),
                loan.getBook().getId(),
                loan.getBook().getTitle(),
                loan.getBorrowedAt(),
                loan.getDueDate(),
                loan.getReturnedAt(),
                loan.getRenewCount(),
                status,
                overdueDays,
                lateFee);
    }

    private String resolveStatus(Loan loan, LocalDate today) {
        if (loan.getReturnedAt() != null) {
            return "RETURNED";
        }
        if (loan.getDueDate().isBefore(today)) {
            return "OVERDUE";
        }
        return "ACTIVE";
    }

    private long calculateOverdueDays(Loan loan, String status, LocalDate today) {
        if ("OVERDUE".equals(status)) {
            return ChronoUnit.DAYS.between(loan.getDueDate(), today);
        }
        if ("RETURNED".equals(status) && loan.getReturnedAt().isAfter(loan.getDueDate())) {
            return ChronoUnit.DAYS.between(loan.getDueDate(), loan.getReturnedAt());
        }
        return 0L;
    }
}
