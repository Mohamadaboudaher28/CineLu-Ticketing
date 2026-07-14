"use strict";

const TICKET_PRICE = 10.00;

const PENDING_RESERVATION_KEY =
    "cinelu.pendingReservation";

const MOVIES = [
    {
        screeningId: "last-horizon-1830",
        title: "The Last Horizon",
        genre: "Science Fiction",
        showtime: "6:30 PM",
        hall: "Hall 1"
    },
    {
        screeningId: "summer-beirut-2015",
        title: "A Summer in Beirut",
        genre: "Drama",
        showtime: "8:15 PM",
        hall: "Hall 2"
    },
    {
        screeningId: "midnight-evidence-2200",
        title: "Midnight Evidence",
        genre: "Crime Thriller",
        showtime: "10:00 PM",
        hall: "Hall 3"
    }
];

const state = {
    selectedMovie: MOVIES[0],
    seats: [],
    selectedSeats: new Set(),
    pendingReservation: restorePendingReservation(),
    processing: false
};

const elements = {
    movieList:
        document.getElementById("movieList"),

    seatGrid:
        document.getElementById("seatGrid"),

    refreshSeatsButton:
        document.getElementById(
            "refreshSeatsButton"
        ),

    checkoutForm:
        document.getElementById(
            "checkoutForm"
        ),

    customerName:
        document.getElementById(
            "customerName"
        ),

    cardNumber:
        document.getElementById(
            "cardNumber"
        ),

    expiryDate:
        document.getElementById(
            "expiryDate"
        ),

    securityCode:
        document.getElementById(
            "securityCode"
        ),

    payButton:
        document.getElementById(
            "payButton"
        ),

    formMessage:
        document.getElementById(
            "formMessage"
        ),

    summaryMovie:
        document.getElementById(
            "summaryMovie"
        ),

    summaryGenre:
        document.getElementById(
            "summaryGenre"
        ),

    summaryShowtime:
        document.getElementById(
            "summaryShowtime"
        ),

    summaryHall:
        document.getElementById(
            "summaryHall"
        ),

    summarySeats:
        document.getElementById(
            "summarySeats"
        ),

    summaryQuantity:
        document.getElementById(
            "summaryQuantity"
        ),

    summaryTotal:
        document.getElementById(
            "summaryTotal"
        ),

    ticketCard:
        document.getElementById(
            "ticketCard"
        ),

    ticketMovie:
        document.getElementById(
            "ticketMovie"
        ),

    ticketShowtime:
        document.getElementById(
            "ticketShowtime"
        ),

    ticketHall:
        document.getElementById(
            "ticketHall"
        ),

    ticketSeats:
        document.getElementById(
            "ticketSeats"
        ),

    ticketQuantity:
        document.getElementById(
            "ticketQuantity"
        ),

    ticketCustomer:
        document.getElementById(
            "ticketCustomer"
        ),

    ticketTotal:
        document.getElementById(
            "ticketTotal"
        ),

    ticketPayment:
        document.getElementById(
            "ticketPayment"
        ),

    ticketReference:
        document.getElementById(
            "ticketReference"
        ),

    serviceStatusDot:
        document.getElementById(
            "serviceStatusDot"
        ),

    serviceStatusText:
        document.getElementById(
            "serviceStatusText"
        )
};

document.addEventListener(
    "DOMContentLoaded",
    initialize
);

async function initialize() {
    bindEvents();
    formatCardInputs();

    if (state.pendingReservation) {
        const pendingMovie =
            findMovie(
                state.pendingReservation
                    .screeningId
            );

        if (pendingMovie) {
            state.selectedMovie =
                pendingMovie;

            state.selectedSeats =
                new Set(
                    state.pendingReservation
                        .seatIds
                );

            showMessage(
                "A previous reservation is still pending. "
                + "You may retry its payment.",
                "info"
            );

        } else {
            clearPendingReservation();
        }
    }

    updateSelectedMovieCard();
    updateSummary();
    updatePayButtonText();

    await loadSeats();

    window.setInterval(() => {
        if (!state.processing) {
            loadSeats(false);
        }
    }, 5000);
}

function bindEvents() {
    elements.movieList.addEventListener(
        "click",
        handleMovieSelection
    );

    elements.seatGrid.addEventListener(
        "click",
        handleSeatSelection
    );

    elements.refreshSeatsButton.addEventListener(
        "click",
        () => loadSeats(true)
    );

    elements.checkoutForm.addEventListener(
        "submit",
        handleCheckout
    );
}

async function handleMovieSelection(event) {
    const movieButton =
        event.target.closest(
            ".movie-card"
        );

    if (
        !movieButton
        || state.processing
    ) {
        return;
    }

    if (state.pendingReservation) {
        showMessage(
            "Complete the pending payment before "
            + "changing the movie.",
            "error"
        );

        return;
    }

    const selectedMovie =
        findMovie(
            movieButton.dataset.screeningId
        );

    if (!selectedMovie) {
        return;
    }

    if (
        selectedMovie.screeningId
        === state.selectedMovie.screeningId
    ) {
        return;
    }

    state.selectedMovie =
        selectedMovie;

    state.selectedSeats.clear();

    hideTicket();
    clearMessage();

    updateSelectedMovieCard();
    updateSummary();
    updatePayButtonText();

    await loadSeats(false);
}

function handleSeatSelection(event) {
    const seatButton =
        event.target.closest(
            ".seat-button"
        );

    if (
        !seatButton
        || seatButton.disabled
        || state.processing
    ) {
        return;
    }

    if (state.pendingReservation) {
        showMessage(
            "Complete the pending payment before "
            + "selecting another seat group.",
            "error"
        );

        return;
    }

    const seatId =
        seatButton.dataset.seatId;

    if (state.selectedSeats.has(seatId)) {
        state.selectedSeats.delete(seatId);
    } else {
        state.selectedSeats.add(seatId);
    }

    renderSeats();
    updateSummary();
    updatePayButtonText();
    clearMessage();
}

async function loadSeats(
    showRefreshMessage = false
) {
    try {
        const url =
            "/api/seats?screeningId="
            + encodeURIComponent(
                state.selectedMovie
                    .screeningId
            );

        const response = await fetch(
            url,
            {
                method: "GET",
                headers: {
                    "Accept":
                        "application/json"
                }
            }
        );

        if (!response.ok) {
            throw new Error(
                `Seat service returned HTTP ${response.status}.`
            );
        }

        state.seats =
            await response.json();

        if (!state.pendingReservation) {
            removeUnavailableSelections();
        }

        renderSeats();
        updateSummary();
        updatePayButtonText();
        setServiceStatus(true);

        if (showRefreshMessage) {
            showMessage(
                "Seat availability refreshed.",
                "info"
            );
        }

    } catch (error) {
        setServiceStatus(false);

        showMessage(
            "The booking service is currently unavailable.",
            "error"
        );
    }
}

function removeUnavailableSelections() {
    const availableSeatIds =
        new Set(
            state.seats
                .filter(
                    seat =>
                        seat.state
                        === "AVAILABLE"
                )
                .map(
                    seat => seat.seatId
                )
        );

    state.selectedSeats =
        new Set(
            getSelectedSeatIds()
                .filter(
                    seatId =>
                        availableSeatIds.has(
                            seatId
                        )
                )
        );
}

function renderSeats() {
    elements.seatGrid.innerHTML = "";

    const pendingBelongsToMovie =
        state.pendingReservation
        && state.pendingReservation.screeningId
        === state.selectedMovie.screeningId;

    const pendingSeatIds =
        new Set(
            pendingBelongsToMovie
                ? state.pendingReservation.seatIds
                : []
        );

    for (const seat of state.seats) {
        const button =
            document.createElement("button");

        const belongsToPendingReservation =
            pendingSeatIds.has(
                seat.seatId
            );

        button.type = "button";
        button.className = "seat-button";
        button.dataset.seatId = seat.seatId;
        button.textContent = seat.seatId;

        if (
            seat.state === "AVAILABLE"
            && state.selectedSeats.has(
                seat.seatId
            )
        ) {
            button.classList.add("selected");

            button.setAttribute(
                "aria-pressed",
                "true"
            );
        }

        if (seat.state === "LOCKED") {

            if (belongsToPendingReservation) {
                button.classList.add("selected");

                button.title =
                    "Held for your pending payment";

            } else {
                button.classList.add("locked");

                button.title =
                    "Temporarily held";
            }

            button.disabled = true;
        }

        if (seat.state === "SOLD") {
            button.classList.add("sold");
            button.disabled = true;
            button.title = "Sold";
        }

        if (
            state.pendingReservation
            && !belongsToPendingReservation
        ) {
            button.disabled = true;
        }

        elements.seatGrid.appendChild(
            button
        );
    }
}

function updateSelectedMovieCard() {
    document
        .querySelectorAll(".movie-card")
        .forEach(button => {

            const selected =
                button.dataset.screeningId
                === state.selectedMovie
                    .screeningId;

            button.classList.toggle(
                "selected",
                selected
            );
        });
}

function updateSummary() {
    const seatIds =
        getSelectedSeatIds();

    const quantity =
        seatIds.length;

    const estimatedTotal =
        quantity * TICKET_PRICE;

    elements.summaryMovie.textContent =
        state.selectedMovie.title;

    elements.summaryGenre.textContent =
        state.selectedMovie.genre;

    elements.summaryShowtime.textContent =
        `Today · ${state.selectedMovie.showtime}`;

    elements.summaryHall.textContent =
        state.selectedMovie.hall;

    elements.summarySeats.textContent =
        quantity === 0
            ? "Not selected"
            : seatIds.join(", ");

    elements.summaryQuantity.textContent =
        `${quantity} ${
            quantity === 1
                ? "ticket"
                : "tickets"
        }`;

    elements.summaryTotal.textContent =
        formatMoney(
            estimatedTotal,
            "USD"
        );
}

async function handleCheckout(event) {
    event.preventDefault();

    clearMessage();
    hideTicket();

    const validationMessage =
        validateForm();

    if (validationMessage) {
        showMessage(
            validationMessage,
            "error"
        );

        return;
    }

    const selectedSeatIds =
        getSelectedSeatIds();

    state.processing = true;
    setProcessingState(true);

    try {
        let reservationId;
        let reservedSeatIds;
        let reservationScreeningId;

        if (state.pendingReservation) {
            reservationId =
                state.pendingReservation
                    .reservationId;

            reservedSeatIds =
                state.pendingReservation
                    .seatIds;

            reservationScreeningId =
                state.pendingReservation
                    .screeningId;

        } else {
            const reservation =
                await reserveSelectedSeats(
                    selectedSeatIds
                );

            reservationId =
                reservation.reservationId;

            reservedSeatIds =
                reservation.seatIds;

            reservationScreeningId =
                reservation.screeningId;

            state.pendingReservation = {
                reservationId,
                screeningId:
                reservationScreeningId,
                seatIds: [
                    ...reservedSeatIds
                ]
            };

            savePendingReservation();

            state.selectedSeats =
                new Set(
                    reservedSeatIds
                );
        }

        const checkout =
            await completePayment(
                reservationId,
                reservationScreeningId,
                reservedSeatIds
            );

        if (
            checkout.status
            !== "BOOKING_CONFIRMED"
        ) {
            throw new CheckoutError(
                checkout.message
                ?? "The booking could not be confirmed.",
                checkout.status
            );
        }

        clearPendingReservation();

        showConfirmedTicket(
            checkout
        );

        showMessage(
            "Payment approved. "
            + `${checkout.seatIds.length} `
            + "ticket(s) confirmed.",
            "info"
        );

        state.selectedSeats.clear();

        await loadSeats(false);

    } catch (error) {
        await handleCheckoutFailure(
            error
        );

    } finally {
        state.processing = false;
        setProcessingState(false);
    }
}

async function reserveSelectedSeats(
    seatIds
) {
    const response = await fetch(
        "/api/bookings/reserve",
        {
            method: "POST",

            headers: {
                "Content-Type":
                    "application/json",

                "Accept":
                    "application/json"
            },

            body: JSON.stringify({
                screeningId:
                state.selectedMovie
                    .screeningId,

                seatIds
            })
        }
    );

    const body =
        await readJsonSafely(
            response
        );

    if (!response.ok) {
        throw new CheckoutError(
            body?.message
            ?? "The selected seats could not be reserved.",

            body?.status
            ?? "RESERVATION_FAILED"
        );
    }

    return body;
}

async function completePayment(
    reservationId,
    screeningId,
    seatIds
) {
    const cardDigits =
        elements.cardNumber.value
            .replace(/\D/g, "");

    const cardLast4 =
        cardDigits.slice(-4);

    const response = await fetch(
        "/api/bookings/checkout",
        {
            method: "POST",

            headers: {
                "Content-Type":
                    "application/json",

                "Accept":
                    "application/json"
            },

            body: JSON.stringify({
                screeningId,
                seatIds,
                reservationId,

                customerName:
                    elements.customerName
                        .value
                        .trim(),

                paymentMethod:
                    detectPaymentMethod(
                        cardDigits
                    ),

                cardLast4
            })
        }
    );

    const body =
        await readJsonSafely(
            response
        );

    if (!response.ok) {
        throw new CheckoutError(
            body?.message
            ?? "The payment could not be completed.",

            body?.status
            ?? "PAYMENT_FAILED"
        );
    }

    return body;
}

async function handleCheckoutFailure(error) {
    const status =
        error instanceof CheckoutError
            ? error.status
            : "UNEXPECTED_ERROR";

    let message =
        error.message
        || "An unexpected error occurred.";

    if (status === "PAYMENT_DECLINED") {
        message =
            "Payment declined. "
            + "All selected seats were released.";

        clearPendingReservation();
        state.selectedSeats.clear();
    }

    if (
        status
        === "PAYMENT_SERVICE_UNAVAILABLE"
    ) {
        message =
            "The payment service did not respond. "
            + "Your seats remain temporarily held. "
            + "Press Retry payment to try again.";
    }

    if (
        status === "ALREADY_RESERVED"
        || status === "INVALID_RESERVATION"
    ) {
        clearPendingReservation();
        state.selectedSeats.clear();
    }

    if (
        status === "CONFIRMATION_FAILED"
    ) {
        message =
            "Payment was approved, but ticket "
            + "confirmation requires review.";
    }

    showMessage(
        message,
        "error"
    );

    await loadSeats(false);
}

function validateForm() {
    if (getSelectedSeatIds().length === 0) {
        return "Select at least one available seat.";
    }

    if (
        !elements.customerName
            .value
            .trim()
    ) {
        return "Enter the customer name.";
    }

    const cardDigits =
        elements.cardNumber.value
            .replace(/\D/g, "");

    if (cardDigits.length < 4) {
        return "Enter a valid test card number.";
    }

    if (
        !isValidExpiry(
            elements.expiryDate.value
        )
    ) {
        return "Enter a valid expiry date using MM/YY.";
    }

    if (
        !/^\d{3,4}$/.test(
            elements.securityCode.value
        )
    ) {
        return "Enter a valid security code.";
    }

    return null;
}

function showConfirmedTicket(checkout) {
    const confirmedMovie =
        findMovie(
            checkout.screeningId
        )
        ?? state.selectedMovie;

    elements.ticketMovie.textContent =
        confirmedMovie.title;

    elements.ticketShowtime.textContent =
        `Today · ${confirmedMovie.showtime}`;

    elements.ticketHall.textContent =
        confirmedMovie.hall;

    elements.ticketSeats.textContent =
        checkout.seatIds.join(", ");

    elements.ticketQuantity.textContent =
        `${checkout.seatIds.length} ${
            checkout.seatIds.length === 1
                ? "ticket"
                : "tickets"
        }`;

    elements.ticketCustomer.textContent =
        elements.customerName
            .value
            .trim();

    elements.ticketTotal.textContent =
        formatMoney(
            Number(checkout.amount),
            checkout.currency
        );

    elements.ticketPayment.textContent =
        checkout.paymentDisplay;

    elements.ticketReference.textContent =
        createFriendlyReference(
            checkout.transactionId
        );

    elements.ticketCard
        .classList
        .remove("hidden");

    elements.ticketCard.scrollIntoView({
        behavior: "smooth",
        block: "nearest"
    });
}

function createFriendlyReference(
    transactionId
) {
    if (!transactionId) {
        return "Confirmed";
    }

    const compact =
        transactionId
            .replace(/-/g, "")
            .toUpperCase();

    return `PAY-${compact.slice(-8)}`;
}

function findMovie(screeningId) {
    return MOVIES.find(
        movie =>
            movie.screeningId
            === screeningId
    );
}

function getSelectedSeatIds() {
    return Array
        .from(state.selectedSeats)
        .sort();
}

function savePendingReservation() {
    sessionStorage.setItem(
        PENDING_RESERVATION_KEY,
        JSON.stringify(
            state.pendingReservation
        )
    );
}

function restorePendingReservation() {
    const storedValue =
        sessionStorage.getItem(
            PENDING_RESERVATION_KEY
        );

    if (!storedValue) {
        return null;
    }

    try {
        const parsedValue =
            JSON.parse(storedValue);

        if (
            !parsedValue.reservationId
            || !parsedValue.screeningId
            || !Array.isArray(
                parsedValue.seatIds
            )
            || parsedValue.seatIds.length === 0
        ) {
            sessionStorage.removeItem(
                PENDING_RESERVATION_KEY
            );

            return null;
        }

        return parsedValue;

    } catch {
        sessionStorage.removeItem(
            PENDING_RESERVATION_KEY
        );

        return null;
    }
}

function clearPendingReservation() {
    state.pendingReservation = null;

    sessionStorage.removeItem(
        PENDING_RESERVATION_KEY
    );
}

function hideTicket() {
    elements.ticketCard
        .classList
        .add("hidden");
}

function showMessage(message, type) {
    elements.formMessage.textContent =
        message;

    elements.formMessage.className =
        `form-message ${type}`;
}

function clearMessage() {
    elements.formMessage.textContent = "";

    elements.formMessage.className =
        "form-message hidden";
}

function setProcessingState(processing) {
    elements.payButton.disabled =
        processing;

    elements.refreshSeatsButton.disabled =
        processing;

    document
        .querySelectorAll(".movie-card")
        .forEach(button => {
            button.disabled = processing;
        });

    if (processing) {
        elements.payButton.textContent =
            state.pendingReservation
                ? "Retrying payment..."
                : "Reserving seats and processing payment...";

        return;
    }

    updatePayButtonText();
    renderSeats();
}

function updatePayButtonText() {
    if (state.pendingReservation) {
        elements.payButton.textContent =
            "Retry payment";

        return;
    }

    const quantity =
        getSelectedSeatIds().length;

    if (quantity === 0) {
        elements.payButton.textContent =
            "Select seats to continue";

        return;
    }

    elements.payButton.textContent =
        `Reserve ${quantity} ${
            quantity === 1
                ? "seat"
                : "seats"
        } and pay`;
}

function setServiceStatus(online) {
    elements.serviceStatusDot
        .classList
        .remove(
            "online",
            "offline"
        );

    elements.serviceStatusDot
        .classList
        .add(
            online
                ? "online"
                : "offline"
        );

    elements.serviceStatusText.textContent =
        online
            ? "Booking service online"
            : "Booking service offline";
}

function formatCardInputs() {
    elements.cardNumber.addEventListener(
        "input",
        () => {
            const digits =
                elements.cardNumber.value
                    .replace(/\D/g, "")
                    .slice(0, 16);

            elements.cardNumber.value =
                digits.replace(
                    /(\d{4})(?=\d)/g,
                    "$1 "
                );
        }
    );

    elements.expiryDate.addEventListener(
        "input",
        () => {
            const digits =
                elements.expiryDate.value
                    .replace(/\D/g, "")
                    .slice(0, 4);

            elements.expiryDate.value =
                digits.length > 2
                    ? `${digits.slice(0, 2)}/${digits.slice(2)}`
                    : digits;
        }
    );

    elements.securityCode.addEventListener(
        "input",
        () => {
            elements.securityCode.value =
                elements.securityCode.value
                    .replace(/\D/g, "")
                    .slice(0, 4);
        }
    );
}

function detectPaymentMethod(
    cardDigits
) {
    if (cardDigits.startsWith("4")) {
        return "VISA";
    }

    const firstTwoDigits =
        Number(
            cardDigits.slice(0, 2)
        );

    if (
        firstTwoDigits >= 51
        && firstTwoDigits <= 55
    ) {
        return "MASTERCARD";
    }

    return "CARD";
}

function isValidExpiry(value) {
    if (!/^\d{2}\/\d{2}$/.test(value)) {
        return false;
    }

    const month =
        Number(
            value.slice(0, 2)
        );

    return month >= 1
        && month <= 12;
}

function formatMoney(
    amount,
    currency
) {
    return new Intl.NumberFormat(
        "en-US",
        {
            style: "currency",
            currency
        }
    ).format(amount);
}

async function readJsonSafely(
    response
) {
    const contentType =
        response.headers.get(
            "content-type"
        ) ?? "";

    if (
        !contentType.includes(
            "application/json"
        )
    ) {
        return null;
    }

    try {
        return await response.json();

    } catch {
        return null;
    }
}

class CheckoutError extends Error {

    constructor(message, status) {
        super(message);

        this.name = "CheckoutError";
        this.status = status;
    }
}