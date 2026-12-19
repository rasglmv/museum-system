package ru.ithub.app;

public record ExcursionBookingInput(long visitorId, String excursion, String guide,
                                    int peopleCount, boolean paid) {
}
