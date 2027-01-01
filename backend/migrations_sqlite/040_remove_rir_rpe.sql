-- RIR i RPE nie są już częścią dziennika: usuwamy kolumny z serii.
alter table log_sets drop column rpe;
alter table log_sets drop column rir;
