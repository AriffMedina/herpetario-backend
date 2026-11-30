package mx.edu.tecdesoftware.herpetario.domain.service;

import mx.edu.tecdesoftware.herpetario.domain.Reptile;
import mx.edu.tecdesoftware.herpetario.domain.repository.ReptileRepository;
import mx.edu.tecdesoftware.herpetario.domain.repository.SpeciesRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class ReptileService {
    @Autowired
    private ReptileRepository reptileRepository;
    @Autowired
    private SpeciesRepository speciesRepository;

    public List<Reptile> getAll() {
        return reptileRepository.getAll();
    }

    public List<Reptile> getBySpecies(int speciesId) {
        return reptileRepository.getBySpecies(speciesId);
    }

    public Optional<Reptile> getReptile(int reptileId) {
        return reptileRepository.getReptile(reptileId);
    }

    public boolean speciesExists(int speciesId) {
        return speciesRepository.getSpecies(speciesId).isPresent();
    }

    public Reptile save(Reptile reptile) {
        // Ignore any client-sent id so POST always creates
        reptile.setReptileId(null);
        if (reptile.getActive() == null) reptile.setActive(true);
        return withSpecies(reptileRepository.save(reptile));
    }

    public Optional<Reptile> update(int reptileId, Reptile reptile) {
        if (getReptile(reptileId).isEmpty()) return Optional.empty();
        reptile.setReptileId(reptileId);
        if (reptile.getActive() == null) reptile.setActive(true);
        return Optional.of(withSpecies(reptileRepository.save(reptile)));
    }

    /** Records that the reptile ate today, so the app can reset its feeding countdown. */
    public Optional<Reptile> feed(int reptileId) {
        return getReptile(reptileId).map(reptile -> {
            reptile.setLastFeeding(LocalDate.now());
            return withSpecies(reptileRepository.save(reptile));
        });
    }

    public boolean delete(int reptileId) {
        if (getReptile(reptileId).isEmpty()) return false;
        reptileRepository.delete(reptileId);
        return true;
    }

    // A saved entity comes back without its species (the join column is read-only),
    // but the app needs it to render the card, so attach it here.
    private Reptile withSpecies(Reptile reptile) {
        speciesRepository.getSpecies(reptile.getSpeciesId()).ifPresent(reptile::setSpecies);
        return reptile;
    }
}
