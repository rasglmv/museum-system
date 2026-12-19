package ru.ithub.app;

public record ExcursionBooking(long id, long visitorId, String excursion, String guide,
                               int peopleCount, boolean paid) {
}
